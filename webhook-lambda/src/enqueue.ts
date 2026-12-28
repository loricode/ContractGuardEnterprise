export interface Dependencies {
  readSecret(secretId: string): Promise<string>;
  sendMessage(body: string): Promise<string>;
}

/**
 * Recorrido mínimo de infraestructura: leer un secreto y escribir en la cola.
 * La verificación de firma y el filtrado de eventos se añaden en la tarea 4.2.
 */
export async function enqueue(
  secretId: string,
  message: unknown,
  dependencies: Dependencies,
): Promise<{ messageId: string }> {
  const secret = await dependencies.readSecret(secretId);
  if (secret.length === 0) {
    throw new Error('El secreto de la conexión está vacío');
  }
  return { messageId: await dependencies.sendMessage(JSON.stringify(message)) };
}
