import { createSimulator } from './simulator.js';

const port = Number(process.env.PORT ?? 8089);
const server = createSimulator().listen(port, () => console.log(`Simulador de GitHub en el puerto ${port}`));
process.on('SIGTERM', () => {
  server.close();
  server.closeAllConnections();
});
