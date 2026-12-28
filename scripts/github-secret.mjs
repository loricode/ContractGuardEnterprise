// Guarda en Secrets Manager (LocalStack) el token y el secreto de webhook de una conexión.
// Uso: node scripts/github-secret.mjs <id de la conexión>   Los valores se leen de la entrada estándar.
import { spawnSync } from 'node:child_process';
import { dirname, resolve } from 'node:path';
import { createInterface } from 'node:readline';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const id = process.argv[2];
if (!/^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/.test(id ?? '')) {
  console.error('Uso: node scripts/github-secret.mjs <id de la conexión>');
  process.exit(2);
}

const lines = createInterface({ input: process.stdin })[Symbol.asyncIterator]();
async function ask(label) {
  if (process.stdin.isTTY) process.stderr.write(`${label} (se verá al escribir): `);
  return ((await lines.next()).value ?? '').trim();
}
const token = await ask('Token de GitHub');
const webhookSecret = await ask('Secreto del webhook');
process.stdin.destroy();
if (!token || !webhookSecret) {
  console.error('Faltan el token o el secreto del webhook');
  process.exit(2);
}

// Los valores viajan por la entrada estándar: en los argumentos los vería cualquier proceso del equipo.
const command = `
  file=$(mktemp) && trap 'rm -f "$file"' EXIT && cat > "$file"
  if awslocal secretsmanager describe-secret --secret-id "$1" >/dev/null 2>&1; then
    awslocal secretsmanager put-secret-value --secret-id "$1" --secret-string "file://$file"
  else
    awslocal secretsmanager create-secret --name "$1" --secret-string "file://$file"
  fi >/dev/null`;
const result = spawnSync('docker',
  ['compose', 'exec', '-T', 'localstack', 'sh', '-ec', command, 'sh', `contractguard/github/${id}`],
  { cwd: root, input: JSON.stringify({ token, webhookSecret }), encoding: 'utf8' });
if (result.status !== 0) {
  console.error(`No se pudo guardar el secreto: ${result.stderr}`);
  process.exit(1);
}
console.log(`Secreto guardado para la conexión ${id}`);
