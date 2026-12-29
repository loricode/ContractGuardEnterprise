import { defineConfig, devices } from '@playwright/test';

/** Dirección del sistema en marcha; sin ella se prueba la aplicación compilada con respuestas simuladas. */
const stack = process.env.DASHBOARD_URL;

export default defineConfig({
  testDir: 'e2e',
  testMatch: stack ? 'stack.spec.ts' : 'dashboard.spec.ts',
  forbidOnly: true,
  fullyParallel: true,
  workers: 4,
  use: { baseURL: stack ?? 'http://127.0.0.1:4173', locale: 'es-ES', trace: 'retain-on-failure' },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  // Con el sistema real, cada prueba espera varios pasos asíncronos.
  timeout: stack ? 60_000 : 30_000,
  webServer: stack ? undefined : { command: 'npm run preview', url: 'http://127.0.0.1:4173' },
});
