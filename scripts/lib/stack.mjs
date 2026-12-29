// Entorno Compose aislado, con credenciales aleatorias y datos de demostración.
import { execFile, spawnSync } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';

export const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
export const run = promisify(execFile);
const randomSecret = () => randomBytes(16).toString('hex');

export function createStack(name, extraEnv = {}) {
  const env = {
    ...process.env,
    COMPOSE_PROJECT_NAME: name,
    // Sin esto, Compose leería también el .env del entorno normal.
    COMPOSE_DISABLE_ENV_FILE: '1',
    POSTGRES_DB: 'contractguard', POSTGRES_USER: 'contractguard', POSTGRES_PASSWORD: randomSecret(),
    CONTRACTGUARD_DB_APP_PASSWORD: randomSecret(), CONTRACTGUARD_API_KEY: randomSecret(),
    ...extraEnv,
  };
  const compose = async (...args) =>
    (await run('docker', ['compose', ...args], { cwd: root, env, maxBuffer: 64 * 1024 * 1024 })).stdout.trim();
  const urlOf = async (service, port) => `http://${await compose('port', service, String(port))}`;
  const stack = {
    env,
    compose,
    async start() {
      await compose('up', '--detach', '--build', '--wait', 'dashboard', 'github-simulator');
      stack.api = client(await urlOf('engine', 8081), { 'x-api-key': env.CONTRACTGUARD_API_KEY });
      stack.sim = client(await urlOf('github-simulator', 8089));
    },
    remove: () => compose('down', '--volumes', '--rmi', 'local', '--remove-orphans'),
  };
  return stack;
}

const client = (base, headers) => async (method, path, body) => {
  const response = await fetch(base + path, {
    method, headers: { 'content-type': 'application/json', ...headers }, body: body && JSON.stringify(body),
  });
  const text = await response.text();
  return { status: response.status, body: text ? JSON.parse(text) : null };
};

export async function until(description, probe, seconds = 45) {
  const limit = Date.now() + seconds * 1000;
  while (Date.now() < limit) {
    const found = await probe();
    if (found) return found;
    await new Promise((done) => setTimeout(done, 300));
  }
  throw new Error(`Tiempo agotado: ${description}`);
}

export const CONTRACT_PATH = 'api/openapi.yaml';
export const contract = (name) => readFileSync(join(root, 'demo', `${name}.yaml`), 'utf8');

/** Dos proyectos relacionados y uno independiente, ocho servicios y sus dependencias. */
export async function seed({ env, api, sim }) {
  const send = async (target, method, path, body) => {
    const reply = await target(method, path, body);
    if (reply.status >= 300) throw new Error(`${method} ${path}: ${JSON.stringify(reply)}`);
    return reply.body;
  };
  const projects = {};
  for (const [name, description] of [
    ['Ventas', 'Clientes, pedidos y tienda'], ['Facturación', 'Facturas e informes'], ['Logística', 'Envíos'],
  ]) {
    projects[name] = await send(api, 'POST', '/api/v1/projects', { name, description });
  }
  await send(api, 'PUT', `/api/v1/projects/${projects.Ventas.id}/relations/${projects.Facturación.id}`);

  const connections = {};
  const secrets = [];
  for (const [name, members] of [['GitHub comercial', ['Ventas', 'Facturación']], ['GitHub logística', ['Logística']]]) {
    const connection = await send(api, 'POST', '/api/v1/github-connections',
      { name, apiUrl: 'http://github-simulator:8089' });
    const token = randomSecret();
    const webhookSecret = randomSecret();
    secrets.push(token, webhookSecret);
    const saved = spawnSync(process.execPath, [join(root, 'scripts/github-secret.mjs'), connection.id],
      { env, input: `${token}\n${webhookSecret}\n`, encoding: 'utf8' });
    if (saved.status !== 0) throw new Error(saved.stderr);
    for (const member of members) {
      await send(api, 'PUT', `/api/v1/projects/${projects[member].id}/github-connection/${connection.id}`);
      connections[member] = { ...connection, token, webhookSecret };
    }
  }

  const services = {};
  for (const [name, project, ownerTeam, criticality, status, hasContract] of [
    ['customer-api', 'Ventas', 'clientes', 'HIGH', 'ACTIVE', true],
    ['order-api', 'Ventas', 'pedidos', 'CRITICAL', 'ACTIVE', true],
    ['web-store', 'Ventas', 'tienda', 'HIGH', 'ACTIVE', false],
    ['loyalty-app', 'Ventas', 'clientes', 'LOW', 'DEVELOPMENT', false],
    ['billing-service', 'Facturación', 'cobros', 'CRITICAL', 'ACTIVE', true],
    ['finance-reports', 'Facturación', 'finanzas', 'MEDIUM', 'ACTIVE', false],
    ['shipping-api', 'Logística', 'envíos', 'HIGH', 'ACTIVE', true],
    ['tracking-web', 'Logística', 'envíos', 'MEDIUM', 'ACTIVE', false],
  ]) {
    const repository = hasContract ? { repository: `demo/${name}`, contractPath: CONTRACT_PATH } : {};
    services[name] = await send(api, 'POST', '/api/v1/services',
      { projectId: projects[project].id, name, ownerTeam, criticality, status, ...repository });
    if (hasContract) {
      const { token, webhookSecret, webhookUrl } = connections[project];
      await send(sim, 'POST', '/_sim/repositories', { name: `demo/${name}`, token, webhookSecret, webhookUrl,
        files: { [CONTRACT_PATH]: contract(name) } });
      await send(api, 'POST', `/api/v1/services/${services[name].id}/contracts`, { content: contract(name) });
    }
  }
  for (const [consumer, provider, path, fields, testSuite] of [
    ['order-api', 'customer-api', '/customers/{id}', ['response.name'], 'order-contract-tests'],
    ['loyalty-app', 'customer-api', '/customers/{id}', ['response.loyaltyPoints'], null],
    ['billing-service', 'customer-api', '/customers/{id}', ['response.customerId', 'response.email'], 'billing-contract-tests'],
    ['web-store', 'order-api', '/orders', ['response[].orderId', 'response[].total'], 'store-contract-tests'],
    ['billing-service', 'order-api', '/orders/{id}', ['response.total'], 'billing-contract-tests'],
    ['finance-reports', 'billing-service', '/invoices/{id}', ['response.amount'], null],
    ['tracking-web', 'shipping-api', '/shipments/{id}', ['response.status'], 'tracking-contract-tests'],
  ]) {
    await send(api, 'PUT', `/api/v1/services/${services[consumer].id}/dependencies/${services[provider].id}`,
      { operations: [{ method: 'GET', path, fields, testSuite }] });
  }
  return { services, connections, secrets };
}
