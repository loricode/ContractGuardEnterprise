import { GetSecretValueCommand, SecretsManagerClient } from '@aws-sdk/client-secrets-manager';
import { SendMessageCommand, SQSClient } from '@aws-sdk/client-sqs';
import type { LambdaFunctionURLEvent, LambdaFunctionURLResult } from 'aws-lambda';
import { handleWebhook, type Dependencies } from './webhook';

const SECRET_PREFIX = 'contractguard/github/';
const CACHE_MS = 60_000;

const secrets = new SecretsManagerClient({});
const sqs = new SQSClient({});
const cache = new Map<string, { secret: string; expiresAt: number }>();

const dependencies: Dependencies = {
  async readWebhookSecret(connectionId) {
    const cached = cache.get(connectionId);
    if (cached && cached.expiresAt > Date.now()) {
      return cached.secret;
    }
    let value: string | undefined;
    try {
      value = (await secrets.send(new GetSecretValueCommand({ SecretId: SECRET_PREFIX + connectionId }))).SecretString;
    } catch (error) {
      if (error instanceof Error && error.name === 'ResourceNotFoundException') {
        return undefined;
      }
      throw error;
    }
    const secret = parseSecret(value);
    cache.set(connectionId, { secret, expiresAt: Date.now() + CACHE_MS });
    return secret;
  },
  async send(message) {
    await sqs.send(new SendMessageCommand({
      QueueUrl: process.env.QUEUE_URL,
      MessageBody: message.body,
      MessageGroupId: message.groupId,
      MessageDeduplicationId: message.deduplicationId,
    }));
  },
};

/** El error no incluye el valor: podría acabar en los registros. */
function parseSecret(value: string | undefined): string {
  try {
    const secret: unknown = JSON.parse(value ?? '').webhookSecret;
    if (typeof secret === 'string' && secret.length > 0) {
      return secret;
    }
  } catch {
    // Se informa igual que si faltara el campo.
  }
  throw new Error('El secreto de la conexión no contiene webhookSecret');
}

export async function handler(event: LambdaFunctionURLEvent): Promise<LambdaFunctionURLResult> {
  let status: number;
  let message: string;
  try {
    ({ status, message } = await handleWebhook({
      method: event.requestContext.http.method,
      path: event.rawPath,
      headers: event.headers,
      body: Buffer.from(event.body ?? '', event.isBase64Encoded ? 'base64' : 'utf8'),
    }, dependencies));
  } catch (error) {
    console.error('No se pudo procesar el webhook', error instanceof Error ? `${error.name}: ${error.message}` : '');
    status = 500;
    message = 'No se pudo aceptar el evento';
  }
  return {
    statusCode: status,
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ message }),
  };
}
