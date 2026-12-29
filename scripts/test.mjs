// Ejecuta las suites en contenedores independientes y en paralelo.
// Uso: node scripts/test.mjs [suite...]
import { spawn } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const suites = {
  engine: { context: 'engine', target: 'test', memory: '1500m', database: true },
  database: { context: 'database', target: 'test', memory: '512m' },
  lambda: { context: 'webhook-lambda', target: 'test', memory: '768m' },
  cli: { context: 'cli', target: 'test', memory: '1g' },
  simulator: { context: 'github-simulator', target: 'test', memory: '256m' },
  dashboard: { context: 'dashboard', target: 'test', memory: '1g' },
  e2e: { context: 'dashboard', target: 'e2e', memory: '1500m' },
};

const selected = process.argv.slice(2).length ? process.argv.slice(2) : Object.keys(suites);
const unknown = selected.filter((name) => !Object.hasOwn(suites, name));
if (unknown.length) {
  console.error(`Suite desconocida: ${unknown.join(', ')}. Disponibles: ${Object.keys(suites).join(', ')}`);
  process.exit(2);
}

// Base de datos efímera, creada con el mismo Compose y las mismas migraciones que el entorno real.
const project = `contractguard-test-${process.pid}`;
const testEnv = {
  POSTGRES_DB: 'contractguard',
  POSTGRES_USER: 'contractguard',
  POSTGRES_PASSWORD: randomBytes(16).toString('hex'),
  CONTRACTGUARD_DB_APP_PASSWORD: randomBytes(16).toString('hex'),
  CONTRACTGUARD_API_KEY: randomBytes(16).toString('hex'),
};
const compose = (...args) => docker(['compose', '--project-name', project, ...args]);

function docker(args) {
  return new Promise((done) => {
    let output = '';
    const child = spawn('docker', args, { cwd: root, env: { ...process.env, ...testEnv } });
    child.stdout.on('data', (chunk) => (output += chunk));
    child.stderr.on('data', (chunk) => (output += chunk));
    child.on('error', (error) => done({ code: 1, output: `${output}${error.message}\n` }));
    child.on('close', (code) => done({ code: code ?? 1, output }));
  });
}

async function startDatabase() {
  for (const args of [['build', '--quiet', 'db-migrate'], ['up', '--detach', '--wait', 'postgres'], ['run', '--rm', 'db-migrate']]) {
    const result = await compose(...args);
    if (result.code !== 0) return result;
  }
  return { code: 0, output: '' };
}

async function run(name) {
  const { context, target, memory, database } = suites[name];
  const image = `contractguard-test-${name}`;
  const started = Date.now();
  let result;
  const build = docker(['build', '--quiet', '--target', target, '--tag', image, context]);
  try {
    const prepared = await Promise.all([build, database ? startDatabase() : { code: 0 }]);
    result = prepared.find(({ code }) => code !== 0);
    if (!result) {
      const extra = database
        ? ['--network', `container:${project}-postgres-1`, '-e', 'CONTRACTGUARD_DB_APP_PASSWORD', '-e', 'CONTRACTGUARD_API_KEY']
        : [];
      result = await docker(['run', '--rm', '--init', '--ipc=host', '--memory', memory, ...extra, image]);
    }
  } finally {
    if (database) {
      await compose('down', '--volumes');
      await docker(['image', 'rm', '--force', `${project}-db-migrate`]);
    }
  }
  const seconds = ((Date.now() - started) / 1000).toFixed(1);
  console.log(`\n===== ${name}: ${result.code === 0 ? 'CORRECTO' : 'FALLO'} (${seconds} s)\n${result.output.trimEnd()}`);
  return { name, ok: result.code === 0 };
}

const failed = (await Promise.all(selected.map(run))).filter(({ ok }) => !ok);
console.log(failed.length ? `\nFallaron: ${failed.map(({ name }) => name).join(', ')}` : '\nTodas las suites pasaron.');
process.exit(failed.length ? 1 : 0);
