import { expect, test } from '@playwright/test';

// Contra el sistema en marcha, sin datos simulados. Lo ejecuta scripts/smoke-github.mjs.
const analysis = process.env.ANALYSIS_PATH ?? '';

test('muestra los datos reales desde el enlace publicado en GitHub', async ({ page }) => {
  const errors: string[] = [];
  page.on('pageerror', (error) => errors.push(error.message));
  page.on('console', (message) => message.type() === 'error' && errors.push(message.text()));

  await page.goto(analysis);
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('customer-api #1');
  await expect(page.getByText('Bloqueado', { exact: true })).toBeVisible();
  const affected = page.getByRole('table', { name: 'Servicios afectados' });
  await expect(affected).toContainText('billing-service');
  await expect(affected).toContainText('response.email');
  await expect(page.getByRole('table', { name: 'Pruebas recomendadas' })).toContainText('billing-tests');

  await page.getByRole('link', { name: 'Compatibilidad' }).click();
  await expect(page.getByRole('region', { name: /últimos 30 días/ })).toContainText('%');
  await page.getByRole('combobox', { name: /^Proyecto/ }).selectOption({ label: 'Ventas' });
  await expect(page.getByRole('region', { name: 'Proyecto Ventas' })).toContainText('Compartida');
  await page.getByLabel('Incluir proyectos relacionados').check();

  await page.getByRole('link', { name: 'Dependencias' }).click();
  await page.getByRole('button', { name: /billing-service/ }).click();
  await expect(page.getByRole('button', { name: /customer-api/ })).toContainText('Proveedor');

  await page.getByRole('link', { name: 'Análisis' }).click();
  await expect(page.getByRole('table')).toContainText('customer-api #1');

  await page.getByRole('link', { name: 'Servicios' }).click();
  await page.getByRole('link', { name: 'customer-api' }).click();
  await page.getByRole('button', { name: 'Ver el contrato de la revisión 1' }).click();
  await expect(page.getByRole('region', { name: 'Contrato de la revisión 1' })).toContainText('openapi: 3.0.3');

  await page.getByRole('link', { name: 'Laboratorio' }).click();
  await page.getByLabel('Contrato actual', { exact: true }).fill('esto no es un contrato');
  await page.getByLabel('Contrato propuesto', { exact: true }).fill('openapi: 3.0.3\ninfo: {title: A, version: "1"}\npaths: {}');
  await page.getByRole('button', { name: 'Comparar' }).click();
  await expect(page.locator('#base-errors')).toBeVisible();

  // El navegador registra como error la respuesta 422 esperada del laboratorio.
  expect(errors.filter((error) => !error.includes('422'))).toEqual([]);
});
