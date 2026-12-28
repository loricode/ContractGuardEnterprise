import { createHash, createHmac, timingSafeEqual } from 'node:crypto';

export interface WebhookRequest {
  method: string;
  path: string;
  /** Nombres en minúsculas. */
  headers: Record<string, string | undefined>;
  body: Buffer;
}

export interface WebhookResponse {
  status: number;
  message: string;
}

export interface QueueMessage {
  body: string;
  /** Los mensajes del mismo grupo se procesan en orden. */
  groupId: string;
  deduplicationId: string;
}

export interface Dependencies {
  /** Devuelve `undefined` si la conexión no existe. */
  readWebhookSecret(connectionId: string): Promise<string | undefined>;
  send(message: QueueMessage): Promise<void>;
}

/** Referencias que necesita el motor; nunca contiene contratos ni secretos. */
export interface PullRequestEvent {
  deliveryId: string;
  connectionId: string;
  repository: string;
  pullRequest: number;
  action: 'OPENED' | 'REOPENED' | 'SYNCHRONIZE' | 'CLOSED';
  baseSha: string;
  headSha: string;
  mergeSha: string | null;
  mergedAt: string | null;
  baseRef: string;
  defaultBranch: string;
}

const ROUTE = /^\/webhooks\/([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})\/?$/;
const SHA = /^(?:[0-9a-f]{40}|[0-9a-f]{64})$/;
const ACTIONS = new Set(['opened', 'reopened', 'synchronize', 'closed']);
const UNAUTHORIZED: WebhookResponse = { status: 401, message: 'Firma o conexión no válida' };

export async function handleWebhook(
  request: WebhookRequest,
  dependencies: Dependencies,
): Promise<WebhookResponse> {
  if (request.method !== 'POST') {
    return { status: 405, message: 'Método no admitido' };
  }
  const connectionId = ROUTE.exec(request.path)?.[1];
  const signature = request.headers['x-hub-signature-256'];
  if (!connectionId || !signature) {
    return UNAUTHORIZED;
  }
  const secret = await dependencies.readWebhookSecret(connectionId);
  if (!secret || !isSignedWith(secret, request.body, signature)) {
    return UNAUTHORIZED;
  }

  if (request.headers['x-github-event'] !== 'pull_request') {
    return { status: 200, message: 'Evento ignorado' };
  }
  const deliveryId = request.headers['x-github-delivery'];
  if (!deliveryId || !/^[\w-]{1,100}$/.test(deliveryId)) {
    return { status: 400, message: 'Falta X-GitHub-Delivery o no es válido' };
  }
  let payload: unknown;
  try {
    payload = JSON.parse(request.body.toString('utf8'));
  } catch {
    return { status: 400, message: 'El cuerpo no es JSON; configura el webhook como application/json' };
  }
  const action = text(payload, 'action');
  if (action && !ACTIONS.has(action)) {
    return { status: 200, message: 'Acción ignorada' };
  }
  const event = normalize(payload, deliveryId, connectionId);
  if (!event) {
    return { status: 400, message: 'El evento no contiene los datos esperados' };
  }
  await dependencies.send({
    body: JSON.stringify(event),
    groupId: createHash('sha256').update(`${connectionId}/${event.repository.toLowerCase()}`).digest('hex'),
    deduplicationId: deliveryId,
  });
  return { status: 202, message: 'Evento aceptado' };
}

function isSignedWith(secret: string, body: Buffer, signature: string): boolean {
  const expected = Buffer.from(`sha256=${createHmac('sha256', secret).update(body).digest('hex')}`);
  const received = Buffer.from(signature);
  return expected.length === received.length && timingSafeEqual(expected, received);
}

function normalize(payload: unknown, deliveryId: string, connectionId: string): PullRequestEvent | undefined {
  const action = text(payload, 'action');
  const pullRequest = at(payload, 'pull_request', 'number');
  const repository = text(payload, 'repository', 'full_name');
  const baseSha = text(payload, 'pull_request', 'base', 'sha');
  const headSha = text(payload, 'pull_request', 'head', 'sha');
  const baseRef = text(payload, 'pull_request', 'base', 'ref');
  const defaultBranch = text(payload, 'repository', 'default_branch');
  if (!action || !repository || !baseRef || !defaultBranch
    || !baseSha || !SHA.test(baseSha) || !headSha || !SHA.test(headSha)
    || typeof pullRequest !== 'number' || !Number.isSafeInteger(pullRequest) || pullRequest < 1) {
    return undefined;
  }
  // Antes de fusionar, merge_commit_sha es solo una prueba de GitHub: no se transmite.
  const merged = at(payload, 'pull_request', 'merged') === true;
  const mergeSha = merged ? text(payload, 'pull_request', 'merge_commit_sha') : undefined;
  const mergedAt = merged ? text(payload, 'pull_request', 'merged_at') : undefined;
  if (merged && (!mergeSha || !SHA.test(mergeSha) || !mergedAt || Number.isNaN(Date.parse(mergedAt)))) {
    return undefined;
  }
  return {
    deliveryId,
    connectionId,
    repository,
    pullRequest,
    action: action.toUpperCase() as PullRequestEvent['action'],
    baseSha,
    headSha,
    mergeSha: mergeSha ?? null,
    mergedAt: mergedAt ?? null,
    baseRef,
    defaultBranch,
  };
}

function at(value: unknown, ...path: string[]): unknown {
  return path.reduce<unknown>(
    (current, key) => (typeof current === 'object' && current !== null
      ? (current as Record<string, unknown>)[key] : undefined),
    value,
  );
}

function text(value: unknown, ...path: string[]): string | undefined {
  const found = at(value, ...path);
  return typeof found === 'string' && found.length > 0 ? found : undefined;
}
