export type Decision = 'PASSED' | 'WARNING' | 'BLOCKED';
export type Severity = 'COMPATIBLE' | 'WARNING' | 'BREAKING';
export type Level = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
export type ServiceStatus = 'DEVELOPMENT' | 'ACTIVE' | 'RETIRED';
export type AnalysisStatus = 'PENDING' | 'COMPLETED' | 'INVALID_CONTRACT' | 'FAILED';

export interface Project {
  id: string;
  name: string;
  description: string | null;
  relatedProjectIds: string[];
  githubConnectionId: string | null;
}

export interface GithubConnection {
  id: string;
  name: string;
}

export interface Service {
  id: string;
  projectId: string;
  name: string;
  ownerTeam: string;
  criticality: Level;
  status: ServiceStatus;
  repository: string | null;
  contractPath: string | null;
}

export interface Dependency {
  consumerId: string;
  providerId: string;
  method: string;
  path: string;
  fields: string[];
  testSuite: string | null;
}

export interface Revision {
  number: number;
  declaredVersion: string;
  commitSha: string | null;
  createdAt: string;
}

export interface AnalysisSummary {
  id: string;
  serviceId: string;
  service: string;
  projectId: string;
  pullRequest: number;
  headSha: string;
  status: AnalysisStatus;
  decision: Decision | null;
  riskScore: number | null;
  riskLevel: Level | null;
  createdAt: string;
}

export interface Change {
  rule: string;
  severity: Severity;
  method: string;
  path: string;
  location: string;
  previous: string | null;
  current: string | null;
  explanation: string;
}

export interface Rename {
  method: string;
  path: string;
  from: string;
  to: string;
  typeChanged: boolean;
}

export interface Comparison {
  severity: Severity;
  changes: Change[];
  possibleRenames: Rename[];
}

export interface Affected {
  service: { id: string; name: string; project: string; criticality: Level; status: ServiceStatus };
  kind: 'CONFIRMED' | 'POTENTIAL' | 'TRANSITIVE';
  severity: Severity;
  path: string[];
  changes: Change[];
}

export interface Report {
  decision: Decision;
  reasons: string[];
  risk: {
    score: number;
    level: Level;
    contributions: { factor: string; points: number; maximum: number; explanation: string }[];
  };
  comparison: Comparison;
  affectedServices: Affected[];
  recommendedTests: { consumer: string; method: string; path: string; suite: string | null }[];
}

export interface Analysis {
  id: string;
  serviceId: string;
  service: string;
  pullRequest: number;
  baseSha: string;
  headSha: string;
  status: AnalysisStatus;
  report: Report | null;
  error: string | null;
  createdAt: string;
  completedAt: string | null;
}

export interface Week {
  start: string;
  analyses: number;
  withBreaking: number;
  compatibilityPercentage: number | null;
}

export interface Compatibility {
  passed: number;
  warning: number;
  blocked: number;
  undecided: number;
  compatibilityPercentage: number | null;
  weeks: Week[];
  riskiestServices: { serviceId: string; service: string; analysisId: string; riskScore: number; riskLevel: Level }[];
}

/** Error con un mensaje que puede mostrarse tal cual. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly problem: { baseErrors?: string[]; headErrors?: string[] } = {},
  ) {
    super(message);
  }

  /** Repetir una petición rechazada por su contenido daría el mismo resultado. */
  get canRetry(): boolean {
    return this.status === 0 || this.status >= 500;
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response;
  try {
    response = await fetch(new URL(`/api/v1${path}`, window.location.origin), init);
  } catch (error) {
    if (init?.signal?.aborted) throw error;
    throw new ApiError(0, 'No se pudo conectar con ContractGuard.');
  }
  // Un proxy puede responder con HTML cuando el motor no está disponible.
  const body = await response.json().catch(() => undefined);
  if (response.ok && body !== undefined) {
    return body as T;
  }
  if (response.status >= 400 && response.status < 500 && typeof body?.detail === 'string') {
    throw new ApiError(response.status, body.detail, body);
  }
  throw new ApiError(response.ok ? 502 : response.status, 'El motor de ContractGuard no está disponible.');
}

export const getJson = <T,>(path: string, signal?: AbortSignal) => request<T>(path, { signal });

export const compareContracts = (base: string, head: string) =>
  request<Comparison>('/contracts/comparisons', {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ base, head }),
  });
