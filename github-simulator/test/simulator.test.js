import assert from 'node:assert/strict';
import { createHmac } from 'node:crypto';
import { once } from 'node:events';
import { createServer } from 'node:http';
import { after, before, beforeEach, test } from 'node:test';
import { createSimulator } from '../src/simulator.js';

const SECRET = 'secreto';
let received;
let simulator;
let webhook;
let base;
let repo;
let count = 0;

const listen = async (server) => {
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  return `http://127.0.0.1:${server.address().port}`;
};

async function call(method, path, body, token = 'token') {
  const response = await fetch(base + path, {
    method,
    headers: { authorization: `Bearer ${token}`, accept: 'application/vnd.github.raw+json' },
    body: body && JSON.stringify(body),
  });
  const text = await response.text();
  let json;
  try { json = JSON.parse(text); } catch { /* archivo en bruto */ }
  return { status: response.status, text, json };
}

before(async () => {
  simulator = createSimulator();
  base = await listen(simulator);
  webhook = createServer(async (request, response) => {
    const chunks = [];
    for await (const chunk of request) chunks.push(chunk);
    received.push({ headers: request.headers, body: Buffer.concat(chunks) });
    response.writeHead(202).end();
  });
  webhook.url = await listen(webhook);
});

after(() => {
  for (const server of [simulator, webhook]) {
    server.close();
    server.closeAllConnections();
  }
});

beforeEach(async () => {
  received = [];
  repo = `demo/repo-${++count}`;
  const created = await call('POST', '/_sim/repositories', {
    name: repo, token: 'token', webhookUrl: webhook.url, webhookSecret: SECRET, files: { 'api/a.yaml': 'uno', b: 'b' },
  });
  assert.equal(created.status, 201);
});

const open = (files) => call('POST', `/_sim/repositories/${repo}/pulls`, { files });

test('envía webhooks firmados con el formato de GitHub', async () => {
  const pull = (await open({ 'api/a.yaml': 'dos' })).json;
  assert.equal(pull.delivery.status, 202);
  const [{ headers, body }] = received;
  assert.equal(headers['x-hub-signature-256'], `sha256=${createHmac('sha256', SECRET).update(body).digest('hex')}`);
  const event = JSON.parse(body);
  assert.equal(event.action, 'opened');
  assert.equal(event.pull_request.head.sha, pull.head.sha);
  assert.equal(event.repository.full_name, repo);
});

test('sirve cada archivo según el commit', async () => {
  const pull = (await open({ 'api/a.yaml': 'dos', b: null })).json;
  const read = (path, sha) => call('GET', `/repos/${repo}/contents/${path}?ref=${sha}`);
  assert.equal((await read('api/a.yaml', pull.base.sha)).text, 'uno');
  assert.equal((await read('api/a.yaml', pull.head.sha)).text, 'dos');
  assert.equal((await read('b', pull.head.sha)).status, 404);
});

test('ofrece una página y la lista de repositorios sin secretos', async () => {
  assert.match((await call('GET', '/')).text, /<title>Simulador de GitHub/);
  const list = await call('GET', '/_sim/repositories');
  assert.ok(list.json.some(({ name }) => name === repo));
  assert.ok(!list.text.includes(SECRET) && !list.text.includes('"token"'));
});

test('exige el token del repositorio', async () => {
  assert.equal((await call('GET', `/repos/${repo}/contents/b`, undefined, 'otro')).status, 401);
  assert.equal((await call('GET', '/user', undefined, 'otro')).status, 401);
});

test('solo fusiona con la comprobación aprobada en el último commit', async () => {
  const pull = (await open({ b: 'nuevo' })).json;
  const merge = () => call('POST', `/_sim/repositories/${repo}/pulls/1/merge`);
  const report = (sha, state) =>
    call('POST', `/repos/${repo}/statuses/${sha}`, { state, context: 'contractguard/quality-gate' });
  assert.equal((await merge()).status, 405);
  await report(pull.head.sha, 'success');
  const next = (await call('POST', `/_sim/repositories/${repo}/pulls/1/commits`, { files: { c: 'c' } })).json;
  assert.equal((await merge()).status, 405);
  await report(next.head.sha, 'failure');
  assert.equal((await merge()).status, 405);
  await report(next.head.sha, 'success');
  const merged = (await merge()).json;
  assert.equal(merged.merged, true);
  assert.equal((await call('GET', `/repos/${repo}/contents/c?ref=${merged.merge_commit_sha}`)).text, 'c');
  assert.equal(JSON.parse(received.at(-1).body).pull_request.merged_at, merged.merged_at);
});

test('crea, pagina y actualiza comentarios', async () => {
  await open({});
  const path = `/repos/${repo}/issues/1/comments`;
  const first = (await call('POST', path, { body: 'uno' })).json;
  await call('POST', path, { body: 'dos' });
  assert.equal((await call('PATCH', `/repos/${repo}/issues/comments/${first.id}`, { body: 'editado' })).status, 200);
  const page = (await call('GET', `${path}?per_page=1&page=1`)).json;
  assert.deepEqual(page.map(({ body }) => body), ['editado']);
  assert.equal(page[0].user.login, (await call('GET', '/user')).json.login);
});

test('repite una entrega con el mismo identificador y simula una caída', async () => {
  await open({});
  await call('POST', `/_sim/repositories/${repo}/pulls/1/redeliver`);
  assert.equal(received[0].headers['x-github-delivery'], received[1].headers['x-github-delivery']);
  await call('PUT', '/_sim/outage', { active: true });
  assert.equal((await call('GET', `/repos/${repo}/pulls/1`)).status, 503);
  await call('PUT', '/_sim/outage', { active: false });
  assert.equal((await call('GET', `/repos/${repo}/pulls/1`)).status, 200);
});
