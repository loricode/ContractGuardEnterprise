// Recorre el sistema completo en un entorno Compose temporal: simulador → Lambda → SQS → motor → simulador y dashboard.
import { execFile, spawnSync } from 'node:child_process';
import { randomBytes, randomUUID } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const secret = () => randomBytes(16).toString('hex');
const env = {
  ...process.env,
  COMPOSE_PROJECT_NAME: `contractguard-smoke-${process.pid}`,
  POSTGRES_DB: 'contractguard', POSTGRES_USER: 'contractguard', POSTGRES_PASSWORD: secret(),
  CONTRACTGUARD_DB_APP_PASSWORD: secret(), CONTRACTGUARD_API_KEY: secret(),
  // Puertos libres: puede ejecutarse con el entorno normal en marcha.
  ENGINE_PORT: '0', LOCALSTACK_PORT: '0', SIMULATOR_PORT: '0', DASHBOARD_PORT: '0',
};
const run = promisify(execFile);
const compose = async (...args) =>
  (await run('docker', ['compose', ...args], { cwd: root, env, maxBuffer: 64 * 1024 * 1024 })).stdout.trim();
const aws = (...args) => compose('exec', '-T', 'localstack', 'awslocal', ...args);
const sleep = (ms) => new Promise((done) => setTimeout(done, ms));
const contract = (version) =>
  readFileSync(join(root, `engine/infrastructure/src/test/resources/contracts/customer-${version}.yaml`), 'utf8');

function check(condition, description, detail = '') {
  if (!condition) throw new Error(`${description}. ${typeof detail === 'string' ? detail : JSON.stringify(detail)}`);
  console.log(`  correcto: ${description}`);
}

async function until(description, probe, seconds = 45) {
  const limit = Date.now() + seconds * 1000;
  let last;
  while (Date.now() < limit) {
    last = await probe();
    if (last) return last;
    await sleep(300);
  }
  throw new Error(`Tiempo agotado: ${description}`);
}

const client = (base, headers = {}) => async (method, path, body) => {
  const response = await fetch(base + path, {
    method, headers: { 'content-type': 'application/json', ...headers }, body: body && JSON.stringify(body),
  });
  const text = await response.text();
  return { status: response.status, body: text ? JSON.parse(text) : null };
};
const urlOf = async (service, port) => `http://${(await compose('port', service, String(port)))}`;

const browserImage = 'contractguard-test-e2e';
const browserBuild = run('docker', ['build', '--quiet', '--target', 'e2e', '--tag', browserImage, 'dashboard'], { cwd: root });
browserBuild.catch(() => { /* se informa al usarla */ });

try {
  const started = Date.now();
  await compose('up', '--detach', '--build', '--wait', 'dashboard', 'github-simulator');
  console.log(`Entorno listo en ${((Date.now() - started) / 1000).toFixed(0)} s`);
  const api = client(await urlOf('engine', 8081), { 'x-api-key': env.CONTRACTGUARD_API_KEY });
  const sim = client(await urlOf('github-simulator', 8089));
  const create = async (path, body) => {
    const reply = await api('POST', path, body);
    if (reply.status !== 201) throw new Error(`${path}: ${JSON.stringify(reply)}`);
    return reply.body;
  };

  const sales = await create('/api/v1/projects', { name: 'Ventas' });
  const billing = await create('/api/v1/projects', { name: 'Facturación' });
  await api('PUT', `/api/v1/projects/${sales.id}/relations/${billing.id}`);
  const connection = await create('/api/v1/github-connections',
    { name: 'Compartida', apiUrl: 'http://github-simulator:8089' });
  for (const project of [sales, billing]) {
    const reply = await api('PUT', `/api/v1/projects/${project.id}/github-connection/${connection.id}`);
    check(reply.status === 200, `${project.name} usa la conexión compartida`, reply);
  }
  const token = secret();
  const webhookSecret = secret();
  const saved = spawnSync(process.execPath, [join(root, 'scripts/github-secret.mjs'), connection.id],
    { env, input: `${token}\n${webhookSecret}\n`, encoding: 'utf8' });
  check(saved.status === 0, 'el secreto se guarda en Secrets Manager', saved.stderr);

  const name = 'demo/customer-api';
  const file = 'api/openapi.yaml';
  const repository = { name, token, webhookUrl: connection.webhookUrl, webhookSecret, files: { [file]: contract('v1') } };
  check((await sim('POST', '/_sim/repositories', repository)).status === 201, 'el simulador crea el repositorio');
  const provider = await create('/api/v1/services', { projectId: sales.id, name: 'customer-api', ownerTeam: 'clientes',
    criticality: 'HIGH', repository: name, contractPath: file });
  const consumer = await create('/api/v1/services', { projectId: billing.id, name: 'billing-service',
    ownerTeam: 'cobros', criticality: 'CRITICAL' });
  await create(`/api/v1/services/${provider.id}/contracts`, { content: contract('v1') });
  await api('PUT', `/api/v1/services/${consumer.id}/dependencies/${provider.id}`,
    { operations: [{ method: 'GET', path: '/customers/{id}', fields: ['response.email'], testSuite: 'billing-tests' }] });

  const pulls = `/_sim/repositories/${name}/pulls`;
  const state = async () => (await sim('GET', `/_sim/repositories/${name}`)).body;
  const statesOf = async (sha) => (await state()).statuses.filter((s) => s.sha === sha).map((s) => s.state);
  const reaches = (sha, expected, seconds) => until(`estado ${expected} en ${sha}`,
    async () => (await statesOf(sha)).at(-1) === expected, seconds);

  console.log('Pull Request incompatible');
  const breaking = (await sim('POST', pulls, { files: { [file]: contract('v2') } })).body;
  check(breaking.delivery.status === 202, 'la Lambda acepta el webhook firmado', breaking.delivery);
  await reaches(breaking.head.sha, 'failure');
  check((await sim('POST', `${pulls}/1/merge`)).status === 405, 'GitHub no permite fusionarlo');
  const comment = await until('comentario', async () => (await state()).comments[0]);
  check(['bloqueado', 'billing-service', 'Facturación', 'billing-tests'].every((text) => comment.body.includes(text)),
    'el comentario explica el bloqueo', comment.body);

  console.log('Firma incorrecta y evento repetido');
  const forged = await sim('POST', '/_sim/repositories', { ...repository, name: 'demo/intruso', webhookSecret: 'otro' });
  check(forged.status === 201, 'existe un repositorio con otro secreto');
  const rejected = (await sim('POST', '/_sim/repositories/demo/intruso/pulls', { files: {} })).body;
  check(rejected.delivery.status === 401, 'la Lambda responde 401 a una firma incorrecta', rejected.delivery);
  const repeated = (await sim('POST', `${pulls}/1/redeliver`)).body;
  check(repeated.delivery.status === 202, 'la entrega repetida se acepta', repeated.delivery);

  console.log('GitHub caído durante el análisis');
  await sim('PUT', '/_sim/outage', { active: true });
  const compatible = (await sim('POST', `${pulls}/1/commits`, { files: { [file]: contract('v1') } })).body;
  await until('primer fallo del motor', async () =>
    (await compose('logs', '--no-log-prefix', 'engine')).includes('se reintentará'));
  check((await statesOf(compatible.head.sha)).length === 0, 'no se publica nada mientras está caído');
  await sim('PUT', '/_sim/outage', { active: false });
  await reaches(compatible.head.sha, 'success');
  await until('comentario actualizado', async () =>
    (await state()).comments[0].body.includes(compatible.head.sha.slice(0, 7)));
  const recovered = await state();
  check(recovered.comments.length === 1, 'al recuperarse se aprueba y se actualiza el único comentario');
  check((await statesOf(breaking.head.sha)).join() === 'pending,failure', 'la entrega repetida no publicó de nuevo');

  console.log('Fusión y cola de fallidos');
  const next = (await sim('POST', pulls, { files: { [file]: contract('v1').replace(/^( *)title:.*$/m, '$1title: Clientes') } })).body;
  await reaches(next.head.sha, 'success');
  const merged = (await sim('POST', `${pulls}/2/merge`)).body;
  const revisions = await until('revisión de la fusión', async () => {
    const found = (await api('GET', `/api/v1/services/${provider.id}/contracts`)).body;
    return found.length === 2 && found;
  });
  check(revisions.some((r) => r.commitSha === merged.merge_commit_sha), 'la fusión registra el contrato vigente');

  const lost = (await sim('POST', pulls, { files: { [file]: contract('v2') } })).body;
  await reaches(lost.head.sha, 'failure');
  // Se envía directamente a la cola de fallidos para no esperar los cinco intentos.
  const queue = async (suffix) => aws('sqs', 'get-queue-url', '--queue-name', `contractguard-events${suffix}.fifo`,
    '--query', 'QueueUrl', '--output', 'text');
  const [eventsUrl, deadUrl] = await Promise.all([queue(''), queue('-dead-letter')]);
  const policy = await aws('sqs', 'get-queue-attributes', '--queue-url', eventsUrl, '--attribute-names', 'RedrivePolicy');
  check(policy.includes('contractguard-events-dead-letter.fifo'), 'SQS mueve los eventos agotados a la cola de fallidos');
  const failedEvent = { deliveryId: randomUUID(), connectionId: connection.id, repository: name, pullRequest: 3,
    action: 'SYNCHRONIZE', baseSha: compatible.base.sha, headSha: lost.head.sha, mergeSha: null, mergedAt: null,
    baseRef: 'main', defaultBranch: 'main' };
  await aws('sqs', 'send-message', '--queue-url', deadUrl, '--message-body', JSON.stringify(failedEvent),
    '--message-group-id', 'prueba', '--message-deduplication-id', failedEvent.deliveryId);
  await reaches(lost.head.sha, 'error');
  check(true, 'un evento agotado deja el commit en error');

  console.log('Dashboard');
  const link = /\]\((http[^)]+\/analyses\/[^)]+)\)/.exec(comment.body)?.[1];
  await browserBuild;
  try {
    await run('docker', ['run', '--rm', '--init', '--ipc=host', '--memory', '1g', '--network', `${env.COMPOSE_PROJECT_NAME}_default`,
      '-e', 'DASHBOARD_URL=http://dashboard:8080', '-e', `ANALYSIS_PATH=${new URL(link).pathname}`, browserImage]);
  } catch (error) {
    throw new Error(`El recorrido por el dashboard falló.\n${error.stdout}`);
  }
  check(true, 'el enlace del comentario abre el análisis y las demás páginas muestran datos reales');

  const logs = await compose('logs', 'engine', 'localstack', 'github-simulator');
  check(![token, webhookSecret].some((value) => logs.includes(value)), 'los secretos no aparecen en los registros');
  console.log('Correcto: el recorrido completo funciona.');
} catch (error) {
  console.error(`FALLO: ${error.message}\n${String(error.stderr ?? '').slice(-3000)}`);
  for (const service of ['infra', 'engine', 'localstack', 'dashboard']) {
    try { console.error(`--- ${service}\n${(await compose('logs', '--no-log-prefix', '--tail', '40', service)).slice(-5000)}`); } catch { /* sin registros */ }
  }
  process.exitCode = 1;
} finally {
  try { await compose('down', '--volumes', '--rmi', 'local', '--remove-orphans'); } catch (error) {
    console.error(`No se pudo limpiar ${env.COMPOSE_PROJECT_NAME}: ${error.stderr}`);
    process.exitCode = 1;
  }
}
