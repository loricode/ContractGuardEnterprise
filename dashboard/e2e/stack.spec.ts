import { expect, test, type APIRequestContext, type Page } from '@playwright/test';

// Contra el sistema en marcha con los datos de demostración. Lo ejecuta scripts/smoke-github.mjs.
const simulator = process.env.SIMULATOR_URL ?? '';
const CONTRACT = 'api/openapi.yaml';
const repositoryUrl = (name: string) => `${simulator}/_sim/repositories/demo/${name}`;

interface Pull {
  number: number;
  head: { sha: string };
  merge_commit_sha: string;
  delivery: { status: number };
}
interface Repository {
  statuses: { sha: string; state: string; target_url: string }[];
  comments: { pullRequest: number; body: string }[];
}

/** Abre un Pull Request que aplica un cambio al contrato publicado y espera su resultado. */
async function propose(request: APIRequestContext, name: string, title: string, state: string, change: (text: string) => string) {
  const files = await (await request.get(repositoryUrl(name))).json() as { files: Record<string, string> };
  const changed = change(files.files[CONTRACT]!);
  expect(changed).not.toBe(files.files[CONTRACT]);
  const reply = await request.post(`${repositoryUrl(name)}/pulls`, { data: { title, files: { [CONTRACT]: changed } } });
  const pull = await reply.json() as Pull;
  expect(pull.delivery.status).toBe(202);
  const read = async () => await (await request.get(repositoryUrl(name))).json() as Repository;
  const states = async () => (await read()).statuses.filter(({ sha }) => sha === pull.head.sha).map((status) => status.state);
  await expect.poll(states, { timeout: 20_000 }).toEqual(['pending', state]);
  await expect.poll(async () => (await read()).comments.filter((c) => c.pullRequest === pull.number).length).toBe(1);
  const { statuses, comments } = await read();
  return {
    pull, states, read,
    comment: comments.find((c) => c.pullRequest === pull.number)!.body,
    analysis: new URL(statuses.find(({ sha }) => sha === pull.head.sha)!.target_url).pathname,
  };
}

function watchErrors(page: Page) {
  const errors: string[] = [];
  page.on('pageerror', (error) => errors.push(error.message));
  page.on('console', (message) => message.type() === 'error' && errors.push(message.text()));
  return errors;
}

test('un cambio compatible se aprueba, se fusiona y actualiza el contrato vigente', async ({ page, request }) => {
  const { pull, comment } = await propose(request, 'order-api', 'Añade un campo', 'success',
    (text) => `${text.trimEnd()}\n        trackingCode: {type: string}\n`);
  expect(comment).toContain('aprobado');

  const merged = await request.post(`${repositoryUrl('order-api')}/pulls/${pull.number}/merge`);
  expect(merged.status()).toBe(200);
  const { merge_commit_sha: commit } = await merged.json() as Pull;

  await page.goto('/services');
  await page.getByRole('link', { name: 'order-api' }).click();
  await expect(async () => {
    await page.reload();
    await expect(page.getByRole('table', { name: 'Revisiones del contrato' })).toContainText(commit.slice(0, 7), { timeout: 1000 });
  }).toPass({ timeout: 20_000 });
  await expect(page.getByRole('rowheader', { name: '2 (vigente)' })).toBeVisible();
});

test('un cambio que solo afecta a un servicio en desarrollo se aprueba con advertencia', async ({ page, request }) => {
  const { comment, analysis } = await propose(request, 'customer-api', 'Retira los puntos', 'success',
    (text) => text.replace(/\n +loyaltyPoints: .*/, ''));
  expect(comment).toContain('aprobado con advertencias');
  expect(comment).toContain('loyalty-app');

  await page.goto(analysis);
  await expect(page.getByText('Con advertencias', { exact: true })).toBeVisible();
  await expect(page.getByRole('table', { name: 'Servicios afectados' })).toContainText('En desarrollo');
});

test('un cambio que rompe un servicio en funcionamiento se bloquea y no puede fusionarse', async ({ page, request }) => {
  const errors = watchErrors(page);
  const { pull, comment, analysis, states, read } = await propose(request, 'customer-api', 'Elimina el correo', 'failure',
    (text) => text.replace(/\n +email: .*/, '').replace(', email]', ']'));
  for (const text of ['bloqueado', 'billing-service', 'Facturación', 'finance-reports', 'billing-contract-tests']) {
    expect(comment).toContain(text);
  }

  // El mismo evento, dos veces: ni otro análisis ni otro comentario.
  const again = await (await request.post(`${repositoryUrl('customer-api')}/pulls/${pull.number}/redeliver`)).json() as Pull;
  expect(again.delivery.status).toBe(202);

  await page.goto(simulator);
  const card = page.getByRole('article', { name: /Elimina el correo/ });
  await expect(card).toContainText('contractguard/quality-gate: fallido');
  await expect(card.getByRole('heading', { name: 'ContractGuard: bloqueado' })).toBeVisible();
  await card.getByRole('button', { name: 'Fusionar' }).click();
  await expect(card).toContainText('Falta la comprobación obligatoria');
  errors.length = 0; // el navegador registra como error el rechazo esperado

  await page.goto(analysis);
  await expect(page.getByText('Bloqueado', { exact: true })).toBeVisible();
  const affected = page.getByRole('table', { name: 'Servicios afectados' });
  await expect(affected).toContainText('customer-api → billing-service → finance-reports');
  await expect(affected).not.toContainText('order-api');

  await page.goto('/analyses');
  await expect(page.getByRole('link', { name: `customer-api #${pull.number}`, exact: true })).toHaveCount(1);
  expect(await states()).toEqual(['pending', 'failure']);
  expect((await read()).comments.filter((c) => c.pullRequest === pull.number)).toHaveLength(1);
  expect(errors).toEqual([]);
});

test('el dashboard muestra los proyectos, sus relaciones y el laboratorio', async ({ page }) => {
  const errors = watchErrors(page);
  await page.goto('/');
  await page.getByRole('combobox', { name: /^Proyecto/ }).selectOption({ label: 'Ventas' });
  await expect(page.getByRole('region', { name: 'Proyecto Ventas' })).toContainText('GitHub comercial');

  await page.getByRole('link', { name: 'Servicios' }).click();
  await expect(page.getByRole('status')).toHaveText('4 servicios');
  await page.getByLabel('Incluir proyectos relacionados').check();
  await expect(page.getByRole('status')).toHaveText('6 servicios');

  await page.getByRole('link', { name: 'Dependencias' }).click();
  await page.getByRole('button', { name: /billing-service/ }).click();
  await expect(page.getByRole('button', { name: /customer-api/ })).toContainText('Proveedor');
  await expect(page.getByRole('button', { name: /finance-reports/ })).toContainText('Consumidor');

  await page.getByRole('link', { name: 'Laboratorio' }).click();
  await page.getByLabel('Contrato actual', { exact: true }).fill('esto no es un contrato');
  await page.getByLabel('Contrato propuesto', { exact: true }).fill('openapi: 3.0.3\ninfo: {title: A, version: "1"}\npaths: {}');
  await page.getByRole('button', { name: 'Comparar' }).click();
  await expect(page.locator('#base-errors')).toBeVisible();
  // El navegador registra como error la respuesta 422 esperada del laboratorio.
  expect(errors.filter((error) => !error.includes('422'))).toEqual([]);
});
