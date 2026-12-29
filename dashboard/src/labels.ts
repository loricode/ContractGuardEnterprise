import type { Affected, AnalysisStatus, Decision, Level, ServiceStatus, Severity } from './api';

export const decisions: Record<Decision, string> = {
  PASSED: 'Aprobado', WARNING: 'Con advertencias', BLOCKED: 'Bloqueado',
};
export const severities: Record<Severity, string> = {
  BREAKING: 'Incompatible', WARNING: 'Advertencia', COMPATIBLE: 'Compatible',
};
export const levels: Record<Level, string> = {
  LOW: 'Bajo', MEDIUM: 'Medio', HIGH: 'Alto', CRITICAL: 'Crítico',
};
export const criticalities: Record<Level, string> = {
  LOW: 'Baja', MEDIUM: 'Media', HIGH: 'Alta', CRITICAL: 'Crítica',
};
export const serviceStatuses: Record<ServiceStatus, string> = {
  ACTIVE: 'En funcionamiento', DEVELOPMENT: 'En desarrollo', RETIRED: 'Retirado',
};
export const analysisStatuses: Record<Exclude<AnalysisStatus, 'COMPLETED'>, string> = {
  PENDING: 'En curso', INVALID_CONTRACT: 'Contrato no válido', FAILED: 'No completado',
};
export const impactKinds: Record<Affected['kind'], string> = {
  CONFIRMED: 'Confirmado', POTENTIAL: 'Posible', TRANSITIVE: 'Indirecto',
};

const factors: Record<string, string> = {
  severity: 'Severidad del cambio', reach: 'Servicios alcanzados', criticality: 'Criticidad de los afectados',
};
export const factorName = (factor: string) => factors[factor] ?? factor;

/** Las explicaciones del motor citan los valores del dominio, como BREAKING. */
export const inSpanish = (text: string) =>
  text.replace(/\b(BREAKING|COMPATIBLE|WARNING)\b/g, (word) => severities[word as Severity].toLowerCase())
    .replace(/\b(LOW|MEDIUM|HIGH|CRITICAL)\b/g, (word) => criticalities[word as Level].toLowerCase());

const dateTime = new Intl.DateTimeFormat('es', { dateStyle: 'medium', timeStyle: 'short' });
const day = new Intl.DateTimeFormat('es', { day: 'numeric', month: 'short', timeZone: 'UTC' });
export const formatDateTime = (value: string) => dateTime.format(new Date(value));
export const formatDay = (value: string) => day.format(new Date(`${value}T00:00:00Z`));
export const shortSha = (sha: string) => sha.slice(0, 7);
export const plural = (count: number, one: string, many: string) => `${count} ${count === 1 ? one : many}`;
