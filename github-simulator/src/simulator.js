import { createHmac, randomBytes, randomUUID } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { createServer } from 'node:http';

const PAGE = readFileSync(new URL('page.html', import.meta.url));
const CHECK = 'contractguard/quality-gate';
const MAX_BODY = 25 * 1024 * 1024;

class HttpError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

const newSha = () => randomBytes(20).toString('hex');

/** Reproduce la parte de GitHub que usa ContractGuard. El estado vive en memoria. */
export function createSimulator() {
  const repositories = new Map();
  let outage = false;
  let nextCommentId = 1;

  function repository(owner, name) {
    const found = repositories.get(`${owner}/${name}`.toLowerCase());
    if (!found) throw new HttpError(404, 'Not Found');
    return found;
  }

  function pullRequest(repo, number) {
    const found = repo.pulls.find((pull) => pull.number === Number(number));
    if (!found) throw new HttpError(404, 'Not Found');
    return found;
  }

  function commit(repo, parent, changes = {}) {
    const files = { ...(parent ? repo.commits.get(parent) : {}) };
    for (const [path, content] of Object.entries(changes)) {
      if (content === null) delete files[path];
      else files[path] = String(content);
    }
    const sha = newSha();
    repo.commits.set(sha, files);
    return sha;
  }

  function pullView(pull) {
    return {
      number: pull.number,
      title: pull.title,
      state: pull.state,
      merged: pull.mergedAt !== null,
      merged_at: pull.mergedAt,
      merge_commit_sha: pull.mergeSha,
      base: { ref: 'main', sha: pull.baseSha },
      head: { ref: `cambio-${pull.number}`, sha: pull.headSha },
    };
  }

  async function notify(repo, pull, action) {
    pull.lastDelivery = {
      id: randomUUID(),
      body: JSON.stringify({
        action,
        number: pull.number,
        pull_request: pullView(pull),
        repository: { full_name: repo.name, default_branch: 'main' },
      }),
    };
    return deliver(repo, pull);
  }

  async function deliver(repo, pull) {
    const { id, body } = pull.lastDelivery;
    const delivery = { id, pullRequest: pull.number, status: null };
    repo.deliveries.push(delivery);
    try {
      const response = await fetch(repo.webhookUrl, {
        method: 'POST',
        headers: {
          'content-type': 'application/json',
          'x-github-event': 'pull_request',
          'x-github-delivery': id,
          'x-hub-signature-256': `sha256=${createHmac('sha256', repo.webhookSecret).update(body).digest('hex')}`,
        },
        body,
        signal: AbortSignal.timeout(30_000),
      });
      await response.arrayBuffer();
      delivery.status = response.status;
    } catch (error) {
      delivery.error = String(error.cause?.message ?? error.message);
    }
    return { ...pullView(pull), delivery };
  }

  const lastState = (repo, sha) =>
    repo.statuses.findLast((status) => status.sha === sha && status.context === CHECK)?.state;

  function repositoryView(repo) {
    const { name, main, statuses, comments, deliveries } = repo;
    return { name, main, files: repo.commits.get(main), pulls: repo.pulls.map(pullView), statuses, comments, deliveries };
  }

  /** Sustituye a la web de GitHub. */
  async function control(method, parts, body) {
    if (method === 'PUT' && parts[0] === 'outage') {
      outage = body.active === true;
      return [200, { active: outage }];
    }
    if (parts[0] !== 'repositories') throw new HttpError(404, 'Not Found');
    if (method === 'GET' && parts.length === 1) return [200, [...repositories.values()].map(repositoryView)];
    if (method === 'POST' && parts.length === 1) {
      const { name, token, webhookUrl, webhookSecret, files } = body;
      if (!/^[\w.-]+\/[\w.-]+$/.test(name ?? '') || !token || !webhookUrl || !webhookSecret) {
        throw new HttpError(422, 'Faltan name, token, webhookUrl o webhookSecret');
      }
      if (repositories.has(name.toLowerCase())) throw new HttpError(409, 'El repositorio ya existe');
      const repo = {
        name, token, webhookUrl, webhookSecret,
        commits: new Map(), pulls: [], statuses: [], comments: [], deliveries: [],
      };
      repo.main = commit(repo, null, files);
      repositories.set(name.toLowerCase(), repo);
      return [201, { name, main: repo.main }];
    }
    const repo = repository(parts[1], parts[2]);
    if (method === 'GET' && parts.length === 3) {
      return [200, repositoryView(repo)];
    }
    if (method !== 'POST' || parts[3] !== 'pulls') throw new HttpError(404, 'Not Found');
    if (parts.length === 4) {
      const pull = {
        number: repo.pulls.length + 1, title: body.title ?? 'Cambio', state: 'open',
        baseSha: repo.main, headSha: commit(repo, repo.main, body.files), mergeSha: null, mergedAt: null,
      };
      repo.pulls.push(pull);
      return [201, await notify(repo, pull, 'opened')];
    }
    const pull = pullRequest(repo, parts[4]);
    if (parts[5] === 'redeliver') return [200, await deliver(repo, pull)];
    if (pull.state !== 'open') throw new HttpError(409, 'El Pull Request está cerrado');
    if (parts[5] === 'commits') {
      pull.headSha = commit(repo, pull.headSha, body.files);
      return [201, await notify(repo, pull, 'synchronize')];
    }
    if (parts[5] === 'merge') {
      // Igual que una rama protegida que exige la comprobación.
      if (lastState(repo, pull.headSha) !== 'success') {
        throw new HttpError(405, `Falta la comprobación obligatoria ${CHECK}`);
      }
      const head = repo.commits.get(pull.headSha);
      const base = repo.commits.get(pull.baseSha);
      const changes = {};
      for (const path of new Set([...Object.keys(base), ...Object.keys(head)])) {
        if (base[path] !== head[path]) changes[path] = head[path] ?? null;
      }
      repo.main = commit(repo, repo.main, changes);
      Object.assign(pull, { state: 'closed', mergeSha: repo.main, mergedAt: new Date().toISOString() });
      return [200, await notify(repo, pull, 'closed')];
    }
    if (parts[5] === 'close') {
      pull.state = 'closed';
      return [200, await notify(repo, pull, 'closed')];
    }
    throw new HttpError(404, 'Not Found');
  }

  /** API REST de GitHub. */
  function api(method, parts, query, body, token, accept) {
    if (outage) throw new HttpError(503, 'Service Unavailable');
    if (parts[0] === 'user') {
      if (![...repositories.values()].some((repo) => repo.token === token)) throw new HttpError(401, 'Bad credentials');
      return [200, { login: loginOf(token) }];
    }
    if (parts[0] !== 'repos') throw new HttpError(404, 'Not Found');
    const repo = repository(parts[1], parts[2]);
    if (repo.token !== token) throw new HttpError(401, 'Bad credentials');
    const route = `${method} ${parts[3]}`;

    if (route === 'GET contents') {
      const content = repo.commits.get(query.get('ref') ?? repo.main)?.[parts.slice(4).join('/')];
      if (content === undefined) throw new HttpError(404, 'Not Found');
      return accept.includes('raw') ? [200, content]
        : [200, { encoding: 'base64', content: Buffer.from(content).toString('base64') }];
    }
    if (route === 'GET pulls') return [200, pullView(pullRequest(repo, parts[4]))];
    if (route === 'POST statuses') {
      if (!repo.commits.has(parts[4])) throw new HttpError(422, 'No commit found');
      if (!['pending', 'success', 'failure', 'error'].includes(body.state) || (body.description ?? '').length > 140) {
        throw new HttpError(422, 'Validation Failed');
      }
      repo.statuses.push({ sha: parts[4], ...body });
      return [201, body];
    }
    if (parts[3] === 'issues' && parts[4] === 'comments' && method === 'PATCH') {
      const comment = repo.comments.find(({ id }) => id === Number(parts[5]));
      if (!comment) throw new HttpError(404, 'Not Found');
      comment.body = checkedBody(body);
      return [200, comment];
    }
    if (parts[3] === 'issues' && parts[5] === 'comments') {
      const pull = pullRequest(repo, parts[4]);
      if (method === 'GET') {
        const size = Math.min(Number(query.get('per_page') ?? 30), 100);
        const start = (Number(query.get('page') ?? 1) - 1) * size;
        return [200, repo.comments.filter((c) => c.pullRequest === pull.number).slice(start, start + size)];
      }
      if (method === 'POST') {
        const comment = {
          id: nextCommentId++, pullRequest: pull.number, user: { login: loginOf(token) }, body: checkedBody(body),
        };
        repo.comments.push(comment);
        return [201, comment];
      }
    }
    throw new HttpError(404, 'Not Found');
  }

  return createServer(async (request, response) => {
    let status;
    let result;
    try {
      const url = new URL(request.url, 'http://localhost');
      const parts = url.pathname.split('/').filter(Boolean).map(decodeURIComponent);
      if (parts.length === 0 && request.method === 'GET') {
        response.writeHead(200, { 'content-type': 'text/html; charset=utf-8' }).end(PAGE);
        return;
      }
      const body = await readJson(request);
      if (parts[0] === 'health') [status, result] = [200, { status: 'UP' }];
      else if (parts[0] === '_sim') [status, result] = await control(request.method, parts.slice(1), body);
      else {
        const token = (request.headers.authorization ?? '').replace(/^Bearer /, '');
        [status, result] = api(request.method, parts, url.searchParams, body, token, request.headers.accept ?? '');
      }
    } catch (error) {
      if (!(error instanceof HttpError)) console.error(error);
      status = error.status ?? 500;
      result = { message: error.message };
    }
    const raw = typeof result === 'string';
    response.writeHead(status, { 'content-type': raw ? 'text/plain; charset=utf-8' : 'application/json' });
    response.end(raw ? result : JSON.stringify(result));
  });
}

const loginOf = (token) => `bot-${createHmac('sha256', 'login').update(token).digest('hex').slice(0, 8)}`;

function checkedBody(body) {
  if (typeof body.body !== 'string' || body.body.length === 0 || body.body.length > 65_536) {
    throw new HttpError(422, 'Validation Failed');
  }
  return body.body;
}

async function readJson(request) {
  const chunks = [];
  let size = 0;
  for await (const chunk of request) {
    size += chunk.length;
    if (size > MAX_BODY) throw new HttpError(413, 'Payload Too Large');
    chunks.push(chunk);
  }
  if (size === 0) return {};
  try {
    const body = JSON.parse(Buffer.concat(chunks).toString('utf8'));
    if (typeof body === 'object' && body !== null) return body;
  } catch { /* se responde abajo */ }
  throw new HttpError(400, 'Problems parsing JSON');
}
