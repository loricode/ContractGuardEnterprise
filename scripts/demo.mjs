// Demostración completa, sin cuentas de GitHub ni de AWS.
// Uso: node scripts/demo.mjs        Crea el entorno desde cero y abre tres Pull Requests.
//      node scripts/demo.mjs stop   Lo elimina con todos sus datos.
import { createServer } from 'node:net';
import { CONTRACT_PATH, contract, createStack, seed, until } from './lib/stack.mjs';

const command = process.argv[2] ?? 'start';
if (!['start', 'stop'].includes(command)) {
  console.error('Uso: node scripts/demo.mjs [start|stop]');
  process.exit(2);
}

/** Windows reserva rangos de puertos que cambian al reiniciar: si el habitual no sirve, se usa el siguiente. */
async function freePort(port) {
  const isFree = await new Promise((done) => {
    const server = createServer().once('error', () => done(false));
    server.listen(port, '127.0.0.1', () => server.close(() => done(true)));
  });
  return isFree ? port : freePort(port + 1);
}

const pullRequests = [
  ['order-api', 'aprobado', 'Añade el código de seguimiento al pedido', 'success'],
  ['customer-api', 'advertencia', 'Retira los puntos de fidelidad', 'success'],
  ['customer-api', 'bloqueado', 'Renombra customerId y elimina el correo', 'failure'],
];

try {
  // Proyecto propio, sin relación con los datos del entorno normal. Se empieza siempre desde cero
  // porque el simulador y LocalStack solo guardan datos en memoria.
  await createStack('contractguard-demo').compose('down', '--volumes', '--remove-orphans');
  if (command === 'stop') {
    console.log('Demostración eliminada.');
    process.exit(0);
  }
  console.log('Preparando el entorno. La primera vez se descargan imágenes y puede tardar varios minutos…');
  const ports = {};
  for (const [name, preferred] of [['ENGINE_PORT', 8081], ['DASHBOARD_PORT', 8088], ['SIMULATOR_PORT', 8089], ['LOCALSTACK_PORT', 4566]]) {
    ports[name] = String(await freePort(preferred));
  }
  const stack = createStack('contractguard-demo', ports);
  await stack.start();
  await seed(stack);
  for (const [service, variant, title, expected] of pullRequests) {
    const repository = `/_sim/repositories/demo/${service}`;
    const { body: pull } = await stack.sim('POST', `${repository}/pulls`,
      { title, files: { [CONTRACT_PATH]: contract(`${service}.${variant}`) } });
    await until(`resultado de ${title}`, async () => (await stack.sim('GET', repository)).body.statuses
      .some(({ sha, state }) => sha === pull.head.sha && state === expected));
    console.log(`  ${service} #${pull.number}: ${variant}`);
  }
  console.log(`
Listo:
  Pull Requests  http://127.0.0.1:${ports.SIMULATOR_PORT}
  Dashboard      http://127.0.0.1:${ports.DASHBOARD_PORT}
  API            http://127.0.0.1:${ports.ENGINE_PORT}/swagger-ui/index.html
  Clave de API   ${stack.env.CONTRACTGUARD_API_KEY} (solo para esta demostración)

Para eliminarla: node scripts/demo.mjs stop`);
} catch (error) {
  console.error(`No se pudo preparar la demostración: ${error.message}\n${String(error.stderr ?? '').slice(-2000)}`);
  process.exitCode = 1;
}
