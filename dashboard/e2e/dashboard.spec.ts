import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { answer, BILLING, BLOCKED, CUSTOMER, INVALID } from '../test/fixtures';

const pages = {
  resumen: '/',
  servicios: '/services',
  servicio: `/services/${CUSTOMER}`,
  grafo: `/graph?service=${BILLING}`,
  historial: '/analyses',
  bloqueado: `/analyses/${BLOCKED}`,
  invalido: `/analyses/${INVALID}`,
  laboratorio: '/lab',
};

test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/**', (route) => {
    const request = route.request();
    const reply = answer(request.method(), new URL(request.url()), request.postDataJSON() ?? undefined);
    return route.fulfill({ status: reply.status, json: reply.body });
  });
});

async function visit(page: Page, address: string) {
  const errors: string[] = [];
  page.on('pageerror', (error) => errors.push(error.message));
  page.on('console', (message) => message.type() === 'error' && errors.push(message.text()));
  await page.goto(address);
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await expect(page.getByText('Cargando')).toHaveCount(0);
  return errors;
}

for (const [name, address] of Object.entries(pages)) {
  for (const colorScheme of ['light', 'dark'] as const) {
    test(`${name} es accesible en modo ${colorScheme}`, async ({ page }, info) => {
      await page.emulateMedia({ colorScheme });
      expect(await visit(page, address)).toEqual([]);
      const { violations } = await new AxeBuilder({ page }).analyze();
      expect(violations.map(({ id, nodes }) => [id, nodes.map((node) => node.html)])).toEqual([]);
      await page.screenshot({ path: info.outputPath(`${name}-${colorScheme}.png`), fullPage: true });
    });
  }

  test(`${name} cabe en un móvil`, async ({ page }, info) => {
    await page.setViewportSize({ width: 375, height: 800 });
    await visit(page, address);
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(375);
    await page.screenshot({ path: info.outputPath(`${name}-movil.png`), fullPage: true });
  });
}

test('se puede llegar solo con el teclado al detalle de un servicio del grafo', async ({ page }) => {
  await visit(page, '/');
  await page.keyboard.press('Tab');
  await expect(page.getByRole('link', { name: 'Ir al contenido' })).toBeFocused();
  await page.keyboard.press('Enter');
  await page.keyboard.press('Tab');
  await expect(page.getByRole('combobox', { name: /^Proyecto/ })).toBeFocused();

  await page.getByRole('link', { name: 'Dependencias' }).focus();
  await page.keyboard.press('Enter');
  await expect(page.getByRole('heading', { level: 1, name: 'Dependencias' })).toBeFocused();
  const node = page.getByRole('button', { name: /billing-service/ });
  for (let i = 0; i < 10 && !(await node.evaluate((element) => element === document.activeElement)); i++) {
    await page.keyboard.press('Tab');
  }
  await page.keyboard.press('Space');
  await expect(page.getByRole('complementary')).toContainText('billing-service');
});

test('los filtros responden al instante', async ({ page }) => {
  await visit(page, '/services');
  await page.getByRole('combobox', { name: /^Proyecto/ }).selectOption({ label: 'Ventas' });
  await page.getByLabel('Incluir proyectos relacionados').check();
  await expect(page.getByRole('status')).toHaveText('4 servicios');
});
