// Recorre el sistema completo en un entorno temporal con los datos de demostración.
// Playwright prueba el flujo normal; después se provocan los fallos que exigen controlar el entorno.
import { spawnSync } from 'node:child_process';
import { randomUUID } from 'node:crypto';
import { join } from 'node:path';
import { CONTRACT_PATH, contract, createStack, root, run, seed, until } from './lib/stack.mjs';

const stack = createStack(`contractguard-smoke-${process.pid}`, {
  // Puertos libres: puede ejecutarse con el entorno normal en marcha.
  ENGINE_PORT: '0', LOCALSTACK_PORT: '0', SIMULATOR_PORT: '0', DASHBOARD_PORT: '0',
});
const aws = (...args) => stack.compose('exec', '-T', 'localstack', 'awslocal', ...args);

function check(condition, description, detail = '') {
  if (!condition) throw new Error(`${description}. ${typeof detail === 'string' ? detail : JSON.stringify(detail)}`);
  console.log(`  correcto: ${description}`);
}

const browserImage = 'contractguard-test-e2e';
const browserBuild = run('docker', ['build', '--quiet', '--target', 'e2e', '--tag', browserImage, 'dashboard'], { cwd: root });
const cliImage = 'contractguard-test-cli-runtime';
const cliBuild = run('docker', ['build', '--quiet', '--target', 'runtime', '--tag', cliImage, 'cli'], { cwd: root });
cliBuild.catch(() => { /* se informa al usarla */ });
browserBuild.catch(() => { /* se informa al usarla */ });

async function browse() {
  await browserBuild;
  try {
    const { stdout } = await run('docker', ['run', '--rm', '--init', '--ipc=host', '--memory', '1g',
      '--network', `${stack.env.COMPOSE_PROJECT_NAME}_default`, '-e', 'DASHBOARD_URL=http://dashboard:8080',
      '-e', 'SIMULATOR_URL=http://github-simulator:8089', browserImage]);
    console.log(stdout.split('\n').filter((line) => /[✓✘]|passed/.test(line)).join('\n'));
  } catch (error) {
    throw new Error(`El recorrido con Playwright falló.\n${error.stdout ?? error.message}`);
  }
}

/** Ejecuta la CLI contra el motor real, dentro de la red del entorno. */
function cli(...args) {
  const { status, stdout, stderr } = spawnSync('docker', ['run', '--rm', '--network', `${stack.env.COMPOSE_PROJECT_NAME}_default`,
    '-e', 'CONTRACTGUARD_URL=http://engine:8081', '-v', `${join(root, 'demo')}:/demo:ro`, cliImage, ...args], { encoding: 'utf8' });
  return { status, stdout, stderr };
}

try {
  const started = Date.now();
  await stack.start();
  const { connections, secrets } = await seed(stack);
  console.log(`Entorno y datos listos en ${((Date.now() - started) / 1000).toFixed(0)} s`);

  console.log('CLI');
  await cliBuild;
  const checkCustomer = (file, ...rest) => cli('check', '--service', 'customer-api', `/demo/${file}.yaml`, ...rest);
  const blocked = checkCustomer('customer-api.bloqueado');
  check(blocked.status === 1 && blocked.stdout.includes('BLOQUEADO') && blocked.stdout.includes('billing-contract-tests')
    && /billing-service +Facturación +en funcionamiento/.test(blocked.stdout), 'check bloquea con código 1', blocked);
  const warned = checkCustomer('customer-api.advertencia', '--json');
  check(warned.status === 0 && JSON.parse(warned.stdout).decision === 'WARNING', 'check advierte con código 0', warned);
  const compared = cli('diff', '/demo/customer-api.yaml', '/demo/customer-api.bloqueado.yaml');
  check(compared.status === 1 && compared.stdout.includes('response.email'), 'diff detecta el campo eliminado', compared);
  const invalid = checkCustomer('no-existe');
  check(invalid.status === 2 && !invalid.stdout, 'un fallo termina con código 2', invalid);

  console.log('Pull Requests, evento duplicado, fusión y dashboard');
  await browse();

  const { sim } = stack;
  const repository = '/_sim/repositories/demo/shipping-api';
  const state = async () => (await sim('GET', repository)).body;
  const statesOf = async (sha) => (await state()).statuses.filter((s) => s.sha === sha).map((s) => s.state);
  const reaches = (sha, expected) => until(`estado ${expected}`, async () => (await statesOf(sha)).at(-1) === expected);
  const edited = (version) => ({ files: { [CONTRACT_PATH]: contract('shipping-api').replace('1.0.0', version) } });

  console.log('Firma incorrecta');
  const { token, webhookUrl } = connections.Logística;
  await sim('POST', '/_sim/repositories', { name: 'demo/intruso', token, webhookUrl, webhookSecret: 'otro', files: {} });
  const rejected = (await sim('POST', '/_sim/repositories/demo/intruso/pulls', { files: {} })).body;
  check(rejected.delivery.status === 401, 'la Lambda responde 401', rejected.delivery);

  console.log('GitHub caído durante el análisis');
  await sim('PUT', '/_sim/outage', { active: true });
  const pull = (await sim('POST', `${repository}/pulls`, edited('1.0.1'))).body;
  await until('primer fallo del motor', async () =>
    (await stack.compose('logs', '--no-log-prefix', 'engine')).includes('se reintentará'));
  check((await statesOf(pull.head.sha)).length === 0, 'no se publica nada mientras está caído');
  await sim('PUT', '/_sim/outage', { active: false });
  await reaches(pull.head.sha, 'success');
  await until('comentario', async () => (await state()).comments.length === 1);
  check(true, 'al recuperarse se completa y publica sin intervención');

  console.log('Cola de fallidos');
  const next = (await sim('POST', `${repository}/pulls/1/commits`, edited('1.0.2'))).body;
  await reaches(next.head.sha, 'success');
  // Se envía directamente a la cola de fallidos para no esperar los cinco intentos.
  const queue = (suffix) => aws('sqs', 'get-queue-url', '--queue-name', `contractguard-events${suffix}.fifo`,
    '--query', 'QueueUrl', '--output', 'text');
  const [eventsUrl, deadUrl] = await Promise.all([queue(''), queue('-dead-letter')]);
  const policy = await aws('sqs', 'get-queue-attributes', '--queue-url', eventsUrl, '--attribute-names', 'RedrivePolicy');
  check(policy.includes('contractguard-events-dead-letter.fifo'), 'SQS mueve ahí los eventos agotados');
  const failed = { deliveryId: randomUUID(), connectionId: connections.Logística.id, repository: 'demo/shipping-api',
    pullRequest: 1, action: 'SYNCHRONIZE', baseSha: next.head.sha, headSha: next.head.sha, mergeSha: null,
    mergedAt: null, baseRef: 'main', defaultBranch: 'main' };
  await aws('sqs', 'send-message', '--queue-url', deadUrl, '--message-body', JSON.stringify(failed),
    '--message-group-id', 'prueba', '--message-deduplication-id', failed.deliveryId);
  await reaches(next.head.sha, 'error');
  check(true, 'un evento agotado deja el commit en error');

  const logs = await stack.compose('logs');
  check(!secrets.some((value) => logs.includes(value)), 'los secretos no aparecen en los registros');
  console.log('Correcto: el recorrido completo funciona.');
} catch (error) {
  console.error(`FALLO: ${error.message}\n${String(error.stderr ?? '').slice(-3000)}`);
  for (const service of ['infra', 'engine', 'localstack', 'dashboard']) {
    try {
      console.error(`--- ${service}\n${(await stack.compose('logs', '--no-log-prefix', '--tail', '40', service)).slice(-5000)}`);
    } catch { /* sin registros */ }
  }
  process.exitCode = 1;
} finally {
  try { await stack.remove(); } catch (error) {
    console.error(`No se pudo limpiar ${stack.env.COMPOSE_PROJECT_NAME}: ${error.stderr}`);
    process.exitCode = 1;
  }
}
