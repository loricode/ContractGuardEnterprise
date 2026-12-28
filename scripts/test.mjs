// Ejecuta las suites en contenedores independientes y en paralelo.
// Uso: node scripts/test.mjs [suite...]
import { spawn } from 'node:child_process';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const suites = {
  engine: { context: 'engine', target: 'test', memory: '1500m' },
  database: { context: 'database', target: 'test', memory: '512m' },
  lambda: { context: 'webhook-lambda', target: 'test', memory: '768m' },
  dashboard: { context: 'dashboard', target: 'test', memory: '1g' },
  e2e: { context: 'dashboard', target: 'e2e', memory: '1500m' },
};

const selected = process.argv.slice(2).length ? process.argv.slice(2) : Object.keys(suites);
const unknown = selected.filter((name) => !Object.hasOwn(suites, name));
if (unknown.length) {
  console.error(`Suite desconocida: ${unknown.join(', ')}. Disponibles: ${Object.keys(suites).join(', ')}`);
  process.exit(2);
}

function docker(args) {
  return new Promise((done) => {
    let output = '';
    const child = spawn('docker', args, { cwd: root });
    child.stdout.on('data', (chunk) => (output += chunk));
    child.stderr.on('data', (chunk) => (output += chunk));
    child.on('error', (error) => done({ code: 1, output: `${output}${error.message}\n` }));
    child.on('close', (code) => done({ code: code ?? 1, output }));
  });
}

async function run(name) {
  const { context, target, memory } = suites[name];
  const image = `contractguard-test-${name}`;
  const started = Date.now();
  let result = await docker(['build', '--quiet', '--target', target, '--tag', image, context]);
  if (result.code === 0) {
    result = await docker(['run', '--rm', '--init', '--ipc=host', '--memory', memory, image]);
  }
  const seconds = ((Date.now() - started) / 1000).toFixed(1);
  console.log(`\n===== ${name}: ${result.code === 0 ? 'CORRECTO' : 'FALLO'} (${seconds} s)\n${result.output.trimEnd()}`);
  return { name, ok: result.code === 0 };
}

const failed = (await Promise.all(selected.map(run))).filter(({ ok }) => !ok);
console.log(failed.length ? `\nFallaron: ${failed.map(({ name }) => name).join(', ')}` : '\nTodas las suites pasaron.');
process.exit(failed.length ? 1 : 0);
