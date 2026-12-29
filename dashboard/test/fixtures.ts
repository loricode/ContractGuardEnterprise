import type {
  Analysis, AnalysisSummary, Change, Comparison, Compatibility, Dependency, GithubConnection, Project, Revision, Service,
} from '../src/api';

/** Datos y respuestas de la API, comunes a Vitest y Playwright. */
const id = (n: number) => `00000000-0000-0000-0000-${String(n).padStart(12, '0')}`;
export const VENTAS = id(1);
export const FACTURACION = id(2);
export const LOGISTICA = id(3);
export const CUSTOMER = id(11);
export const BILLING = id(12);
export const PORTAL = id(13);
export const BLOCKED = id(101);
export const INVALID = id(102);
export const PENDING = id(103);

export const projects: Project[] = [
  { id: FACTURACION, name: 'Facturación', description: null, relatedProjectIds: [VENTAS], githubConnectionId: id(21) },
  { id: LOGISTICA, name: 'Logística', description: null, relatedProjectIds: [], githubConnectionId: null },
  { id: VENTAS, name: 'Ventas', description: 'Venta en línea', relatedProjectIds: [FACTURACION], githubConnectionId: id(21) },
];
const connections: GithubConnection[] = [{ id: id(21), name: 'GitHub comercial' }];

const service = (serviceId: string, projectId: string, name: string, other: Partial<Service> = {}): Service => ({
  id: serviceId, projectId, name, ownerTeam: 'clientes', criticality: 'HIGH', status: 'ACTIVE',
  repository: null, contractPath: null, ...other,
});
export const services: Service[] = [
  service(BILLING, FACTURACION, 'billing-service', { ownerTeam: 'cobros', criticality: 'CRITICAL' }),
  service(CUSTOMER, VENTAS, 'customer-api', { repository: 'demo/customer-api', contractPath: 'api/openapi.yaml' }),
  service(id(14), VENTAS, 'loyalty-api', { status: 'DEVELOPMENT', criticality: 'LOW' }),
  service(id(15), LOGISTICA, 'shipping-api', { ownerTeam: 'envíos' }),
  service(PORTAL, FACTURACION, 'web-portal', { criticality: 'LOW' }),
];
const use = (consumerId: string, providerId: string, path: string, fields: string[] = []): Dependency =>
  ({ consumerId, providerId, method: 'GET', path, fields, testSuite: null });
export const dependencies: Dependency[] = [
  use(BILLING, CUSTOMER, '/customers/{id}', ['response.customerId']),
  use(BILLING, CUSTOMER, '/customers'),
  use(PORTAL, BILLING, '/invoices'),
];
const revisions: Revision[] = [
  { number: 2, declaredVersion: '1.1.0', commitSha: 'c'.repeat(40), createdAt: '2026-12-20T10:00:00Z' },
  { number: 1, declaredVersion: '1.0.0', commitSha: null, createdAt: '2026-12-01T10:00:00Z' },
];

const change = (other: Partial<Change>): Change => ({
  rule: 'response-property-removed', severity: 'BREAKING', method: 'GET', path: '/customers/{id}',
  location: 'response.customerId', previous: 'string', current: null,
  explanation: 'La respuesta ya no incluye el campo', ...other,
});
export const comparison: Comparison = {
  severity: 'BREAKING',
  changes: [
    change({ severity: 'COMPATIBLE', location: 'response.id', previous: null, current: 'string', explanation: 'La respuesta incluye un campo nuevo' }),
    change({}),
    change({ severity: 'WARNING', location: 'parameter.query.limit', previous: '10', current: '20', explanation: 'Cambia el valor predeterminado' }),
  ],
  possibleRenames: [{ method: 'GET', path: '/customers/{id}', from: 'response.customerId', to: 'response.id', typeChanged: false }],
};
const analysis = (other: Partial<Analysis>): Analysis => ({
  id: BLOCKED, serviceId: CUSTOMER, service: 'customer-api', pullRequest: 7, baseSha: 'a'.repeat(40),
  headSha: 'b'.repeat(40), status: 'COMPLETED', report: null, error: null, createdAt: '2026-12-27T10:00:00Z',
  completedAt: '2026-12-27T10:00:02Z', ...other,
});
export const analyses: Analysis[] = [
  analysis({
    report: {
      decision: 'BLOCKED',
      reasons: ['billing-service (Facturación) está en funcionamiento y resultaría afectado por GET /customers/{id} response.customerId'],
      risk: {
        score: 77, level: 'CRITICAL', contributions: [
          { factor: 'severity', points: 40, maximum: 40, explanation: 'Severidad máxima: BREAKING' },
          { factor: 'reach', points: 7, maximum: 30, explanation: 'Consumidores directos: 1; transitivos: 1' },
          { factor: 'criticality', points: 30, maximum: 30, explanation: 'Criticidad máxima entre los afectados: CRITICAL' },
        ],
      },
      comparison,
      affectedServices: [
        {
          service: { id: BILLING, name: 'billing-service', project: 'Facturación', criticality: 'CRITICAL', status: 'ACTIVE' },
          kind: 'CONFIRMED', severity: 'BREAKING', path: ['customer-api', 'billing-service'], changes: [change({})],
        },
        {
          service: { id: PORTAL, name: 'web-portal', project: 'Facturación', criticality: 'LOW', status: 'ACTIVE' },
          kind: 'TRANSITIVE', severity: 'BREAKING', path: ['customer-api', 'billing-service', 'web-portal'], changes: [],
        },
      ],
      recommendedTests: [{ consumer: 'billing-service', method: 'GET', path: '/customers/{id}', suite: 'billing-contract-tests' }],
    },
  }),
  analysis({ id: INVALID, pullRequest: 8, status: 'INVALID_CONTRACT', error: 'Falta paths\nFalta info.title' }),
  analysis({ id: PENDING, pullRequest: 9, status: 'PENDING', completedAt: null }),
];
const summary = (item: Analysis): AnalysisSummary => ({
  id: item.id, serviceId: item.serviceId, service: item.service, projectId: VENTAS, pullRequest: item.pullRequest,
  headSha: item.headSha, status: item.status, decision: item.report?.decision ?? null,
  riskScore: item.report?.risk.score ?? null, riskLevel: item.report?.risk.level ?? null, createdAt: item.createdAt,
});
export const history = analyses.map(summary);

const week = (start: string, total: number, withBreaking: number) => ({
  start, analyses: total, withBreaking,
  compatibilityPercentage: total ? Math.floor((100 * (total - withBreaking)) / total) : null,
});
export const compatibility: Compatibility = {
  passed: 6, warning: 1, blocked: 3, undecided: 2, compatibilityPercentage: 70,
  weeks: [week('2026-11-30', 2, 1), week('2026-12-07', 3, 1), week('2026-12-14', 0, 0), week('2026-12-21', 4, 1), week('2026-12-28', 1, 0)],
  riskiestServices: [{ serviceId: CUSTOMER, service: 'customer-api', analysisId: BLOCKED, riskScore: 77, riskLevel: 'CRITICAL' }],
};
export const noData: Compatibility = {
  passed: 0, warning: 0, blocked: 0, undecided: 0, compatibilityPercentage: null, weeks: [], riskiestServices: [],
};

export interface Answer {
  status: number;
  body: unknown;
}
const ok = (body: unknown): Answer => ({ status: 200, body });

export function answer(method: string, url: URL, body?: { base: string; head: string }): Answer {
  const path = url.pathname.replace('/api/v1', '');
  const inProjects = url.searchParams.getAll('projectId');
  if (method === 'POST' && path === '/contracts/comparisons' && body) {
    const errorsOf = (text: string) => (text.includes('openapi') ? [] : ['Falta la versión de OpenAPI']);
    const problem = { detail: 'Hay contratos no válidos', baseErrors: errorsOf(body.base), headErrors: errorsOf(body.head) };
    return problem.baseErrors.length + problem.headErrors.length ? { status: 422, body: problem } : ok(comparison);
  }
  if (path === '/analyses') {
    const { searchParams: query } = url;
    return ok(history.filter((item) => (!inProjects.length || inProjects.includes(item.projectId))
      && (!query.get('serviceId') || item.serviceId === query.get('serviceId'))
      && (!query.get('decision') || item.decision === query.get('decision'))));
  }
  if (path.startsWith('/analyses/')) {
    const found = analyses.find((item) => path.endsWith(item.id));
    return found ? ok(found) : { status: 404, body: { detail: 'No existe el análisis' } };
  }
  const lists: Record<string, unknown> = {
    '/projects': projects, '/github-connections': connections, '/services': services, '/dependencies': dependencies,
    '/metrics/compatibility': inProjects.length && !inProjects.includes(VENTAS) ? noData : compatibility,
  };
  if (path in lists) return ok(lists[path]);
  if (/\/contracts$/.test(path)) return ok(path.includes(CUSTOMER) ? revisions : []);
  if (/\/contracts\/\d+$/.test(path)) return ok({ content: 'openapi: 3.0.3\ninfo: {title: Customer API}' });
  return { status: 404, body: { detail: `Sin respuesta de prueba para ${path}` } };
}
