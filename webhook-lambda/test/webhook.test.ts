import { createHmac } from 'node:crypto';
import { describe, expect, it, vi } from 'vitest';
import { handleWebhook, type QueueMessage, type WebhookRequest } from '../src/webhook';

const CONNECTION = '0f8fad5b-d9cb-469f-a165-70867728950e';
const SECRET = 'secreto-de-prueba';
const BASE = 'a'.repeat(40);
const HEAD = 'b'.repeat(40);
const MERGE = 'c'.repeat(40);

function payload(action = 'synchronize', pullRequest: object = {}) {
  return {
    action,
    pull_request: {
      number: 7, merged: false, merge_commit_sha: MERGE, merged_at: null,
      base: { sha: BASE, ref: 'main' }, head: { sha: HEAD, ref: 'cambio' }, ...pullRequest,
    },
    repository: { full_name: 'demo/customer-api', default_branch: 'main' },
  };
}

function request(content: unknown, headers: Record<string, string | undefined> = {}): WebhookRequest {
  const body = Buffer.from(typeof content === 'string' ? content : JSON.stringify(content));
  return {
    method: 'POST',
    path: `/webhooks/${CONNECTION}`,
    headers: {
      'x-hub-signature-256': `sha256=${createHmac('sha256', SECRET).update(body).digest('hex')}`,
      'x-github-event': 'pull_request',
      'x-github-delivery': 'entrega-1',
      ...headers,
    },
    body,
  };
}

function setup() {
  const sent: QueueMessage[] = [];
  const readWebhookSecret = vi.fn(async (id: string) => (id === CONNECTION ? SECRET : undefined));
  const send = vi.fn(async (message: QueueMessage) => { sent.push(message); });
  return { sent, readWebhookSecret, send };
}

describe('handleWebhook', () => {
  it.each(['opened', 'reopened', 'synchronize', 'closed'])('encola la acción %s solo con referencias', async (action) => {
    const deps = setup();
    expect((await handleWebhook(request(payload(action)), deps)).status).toBe(202);
    expect(deps.sent).toHaveLength(1);
    expect(deps.sent[0]!.deduplicationId).toBe('entrega-1');
    expect(JSON.parse(deps.sent[0]!.body)).toEqual({
      deliveryId: 'entrega-1', connectionId: CONNECTION, repository: 'demo/customer-api', pullRequest: 7,
      action: action.toUpperCase(), baseSha: BASE, headSha: HEAD, mergeSha: null, mergedAt: null,
      baseRef: 'main', defaultBranch: 'main',
    });
  });

  it('transmite el commit y la fecha de una fusión', async () => {
    const deps = setup();
    const merged = payload('closed', { merged: true, merged_at: '2026-01-02T03:04:05Z' });
    expect((await handleWebhook(request(merged), deps)).status).toBe(202);
    expect(JSON.parse(deps.sent[0]!.body)).toMatchObject({ mergeSha: MERGE, mergedAt: '2026-01-02T03:04:05Z' });
  });

  it('verifica la firma sobre los bytes originales', async () => {
    const deps = setup();
    const body = `${JSON.stringify(payload(), null, 3)}\n`;
    expect((await handleWebhook(request(body), deps)).status).toBe(202);
  });

  it.each([
    ['sin firma', { 'x-hub-signature-256': undefined }],
    ['firma de otra longitud', { 'x-hub-signature-256': 'sha256=abc' }],
    ['firma de otro contenido', { 'x-hub-signature-256': `sha256=${'0'.repeat(64)}` }],
  ])('rechaza %s', async (_name, headers) => {
    const deps = setup();
    expect((await handleWebhook(request(payload(), headers), deps)).status).toBe(401);
    expect(deps.send).not.toHaveBeenCalled();
  });

  it.each([
    '/webhooks/11111111-1111-1111-1111-111111111111', '/webhooks/../otro', '/', `/webhooks/${CONNECTION}/x`,
  ])('rechaza la dirección desconocida %s', async (path) => {
    const deps = setup();
    expect((await handleWebhook({ ...request(payload()), path }, deps)).status).toBe(401);
    expect(deps.send).not.toHaveBeenCalled();
  });

  it('comprueba la firma antes que el tipo de evento', async () => {
    const deps = setup();
    const headers = { 'x-github-event': 'ping', 'x-hub-signature-256': `sha256=${'0'.repeat(64)}` };
    expect((await handleWebhook(request({}, headers), deps)).status).toBe(401);
  });

  it.each([
    ['ping', request({ zen: 'x' }, { 'x-github-event': 'ping' })],
    ['push', request({}, { 'x-github-event': 'push' })],
    ['labeled', request(payload('labeled'))],
  ])('ignora %s sin error', async (_name, ignored) => {
    const deps = setup();
    expect((await handleWebhook(ignored, deps)).status).toBe(200);
    expect(deps.send).not.toHaveBeenCalled();
  });

  it.each([
    ['cuerpo que no es JSON', request('payload=%7B%7D')],
    ['sin identificador de entrega', request(payload(), { 'x-github-delivery': undefined })],
    ['commit mal formado', request(payload('opened', { head: { sha: '../x' } }))],
    ['fusión sin fecha', request(payload('closed', { merged: true }))],
    ['cuerpo nulo', request('null')],
  ])('responde 400: %s', async (_name, invalid) => {
    const deps = setup();
    expect((await handleWebhook(invalid, deps)).status).toBe(400);
    expect(deps.send).not.toHaveBeenCalled();
  });

  it('solo admite POST', async () => {
    expect((await handleWebhook({ ...request(payload()), method: 'GET' }, setup())).status).toBe(405);
  });
});
