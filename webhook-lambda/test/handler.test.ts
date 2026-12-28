import { createHmac } from 'node:crypto';
import { SecretsManagerClient } from '@aws-sdk/client-secrets-manager';
import { SQSClient } from '@aws-sdk/client-sqs';
import type { LambdaFunctionURLEvent } from 'aws-lambda';
import { afterEach, describe, expect, it, vi } from 'vitest';

process.env.AWS_REGION = 'us-east-1';
const { handler } = await import('../src/handler');

const SECRET = 'secreto-de-prueba';
const sha = 'a'.repeat(40);
const body = JSON.stringify({
  action: 'opened',
  pull_request: { number: 1, base: { sha, ref: 'main' }, head: { sha } },
  repository: { full_name: 'demo/ñ', default_branch: 'main' },
});

function event(connection: string, base64 = false): LambdaFunctionURLEvent {
  return {
    rawPath: `/webhooks/${connection}`,
    requestContext: { http: { method: 'POST' } },
    headers: {
      'x-hub-signature-256': `sha256=${createHmac('sha256', SECRET).update(body).digest('hex')}`,
      'x-github-event': 'pull_request',
      'x-github-delivery': 'entrega-1',
    },
    body: base64 ? Buffer.from(body).toString('base64') : body,
    isBase64Encoded: base64,
  } as unknown as LambdaFunctionURLEvent;
}

const connection = (n: number) => `00000000-0000-0000-0000-00000000000${n}`;
const status = async (e: LambdaFunctionURLEvent) => ((await handler(e)) as { statusCode: number }).statusCode;
const secretReturns = (value: string) =>
  vi.spyOn(SecretsManagerClient.prototype, 'send').mockImplementation(async () => ({ SecretString: value }));
const queueWorks = () => vi.spyOn(SQSClient.prototype, 'send').mockImplementation(async () => ({}));

describe('handler', () => {
  afterEach(() => vi.restoreAllMocks());

  it('acepta cuerpos en texto y en base64, y lee el secreto una sola vez', async () => {
    const secrets = secretReturns(JSON.stringify({ token: 't', webhookSecret: SECRET }));
    const queue = queueWorks();
    expect(await status(event(connection(1)))).toBe(202);
    expect(await status(event(connection(1), true))).toBe(202);
    expect(secrets).toHaveBeenCalledTimes(1);
    expect(queue).toHaveBeenCalledTimes(2);
  });

  it('responde 401 si la conexión no existe', async () => {
    vi.spyOn(SecretsManagerClient.prototype, 'send').mockImplementation(async () => {
      throw Object.assign(new Error('no existe'), { name: 'ResourceNotFoundException' });
    });
    expect(await status(event(connection(2)))).toBe(401);
  });

  it('responde 5xx si la cola no está disponible', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {});
    secretReturns(JSON.stringify({ webhookSecret: SECRET }));
    vi.spyOn(SQSClient.prototype, 'send').mockImplementation(async () => { throw new Error('cola caída'); });
    expect(await status(event(connection(3)))).toBe(500);
  });

  it('no escribe en el registro un secreto mal formado', async () => {
    const log = vi.spyOn(console, 'error').mockImplementation(() => {});
    secretReturns('valor-privado');
    expect(await status(event(connection(4)))).toBe(500);
    expect(JSON.stringify(log.mock.calls)).not.toContain('valor-privado');
  });
});
