// Despliega la Lambda en un LocalStack temporal y comprueba que lee un secreto y escribe en SQS.
import { execFileSync } from 'node:child_process';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const name = `contractguard-smoke-${process.pid}`;
const artifact = `${name}-build`;
const image = 'contractguard-lambda-build';
const runtimeImage = 'public.ecr.aws/lambda/nodejs:22';
const temp = mkdtempSync(join(tmpdir(), 'contractguard-'));

const docker = (...args) => execFileSync('docker', args, { cwd: root, encoding: 'utf8', timeout: 120_000 }).trim();
const aws = (...args) => docker('exec', name, 'awslocal', ...args);
const sleep = (ms) => new Promise((done) => setTimeout(done, ms));
const quietly = (action) => { try { action(); } catch { /* la limpieza no oculta el error original */ } };

async function until(description, attempts, check) {
  let last;
  for (let i = 0; i < attempts; i++) {
    try { if (check()) return; } catch (error) { last = error; }
    await sleep(1000);
  }
  throw new Error(`Tiempo agotado: ${description}. ${last?.message ?? ''}`);
}

try {
  // LocalStack la descargaría al crear la función y agotaría la espera de activación.
  try { docker('image', 'inspect', runtimeImage); } catch {
    console.log(`Descargando ${runtimeImage}...`);
    execFileSync('docker', ['pull', '--quiet', runtimeImage], { stdio: 'inherit' });
  }
  docker('build', '--quiet', '--target', 'build', '--tag', image, 'webhook-lambda');
  docker('create', '--name', artifact, image);
  docker('cp', `${artifact}:/workspace/dist/index.js`, join(temp, 'index.js'));
  docker('run', '-d', '--rm', '--name', name, '--memory', '1g',
    '-v', '/var/run/docker.sock:/var/run/docker.sock',
    '-e', 'SERVICES=sqs,lambda,iam,secretsmanager',
    '-e', 'LAMBDA_RUNTIME_ENVIRONMENT_TIMEOUT=60',
    'localstack/localstack:4');
  await until('inicio de LocalStack', 40, () => docker('exec', name, 'curl', '-sf', 'localhost:4566/_localstack/health'));

  docker('cp', join(temp, 'index.js'), `${name}:/tmp/index.js`);
  docker('exec', '-w', '/tmp', name, 'python3', '-m', 'zipfile', '-c', 'function.zip', 'index.js');
  aws('secretsmanager', 'create-secret', '--name', 'smoke', '--secret-string', 'valor-de-prueba');
  const queue = aws('sqs', 'create-queue', '--queue-name', 'smoke', '--query', 'QueueUrl', '--output', 'text');
  aws('lambda', 'create-function', '--function-name', 'smoke', '--runtime', 'nodejs22.x',
    '--handler', 'index.handler', '--timeout', '15', '--memory-size', '256',
    '--role', 'arn:aws:iam::000000000000:role/smoke', '--zip-file', 'fileb:///tmp/function.zip',
    '--environment', JSON.stringify({ Variables: { QUEUE_URL: queue, SECRET_ID: 'smoke' } }));
  await until('activación de la función', 60, () =>
    aws('lambda', 'get-function', '--function-name', 'smoke', '--query', 'Configuration.State', '--output', 'text') === 'Active');

  const response = aws('lambda', 'invoke', '--function-name', 'smoke',
    '--payload', '{"pullRequest":7}', '/tmp/out.json');
  const output = docker('exec', name, 'cat', '/tmp/out.json');
  if (response.includes('FunctionError')) throw new Error(`La función falló: ${output}`);

  const body = aws('sqs', 'receive-message', '--queue-url', queue, '--wait-time-seconds', '5',
    '--query', 'Messages[0].Body', '--output', 'text');
  if (body !== '{"pullRequest":7}') throw new Error(`Mensaje inesperado en la cola: ${body}`);
  console.log(`Correcto: la Lambda leyó el secreto y escribió en SQS. ${output}`);
} catch (error) {
  console.error(`FALLO: ${error.message}`);
  quietly(() => console.error(docker('logs', '--tail', '25', name)));
  process.exitCode = 1;
} finally {
  quietly(() => aws('lambda', 'delete-function', '--function-name', 'smoke'));
  quietly(() => docker('stop', '-t', '5', name));
  quietly(() => docker('rm', artifact));
  rmSync(temp, { recursive: true, force: true });
}
