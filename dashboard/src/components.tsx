import { useEffect, useRef, type ReactNode } from 'react';
import { Link, useLocation } from 'react-router';
import type { AnalysisStatus, Decision, ServiceStatus, Severity } from './api';
import { analysisStatuses, decisions, serviceStatuses, severities } from './labels';
import { useScopeSearch } from './scope';

let previousPath: string | undefined;

/** Título de la página; al navegar recibe el foco para que el lector de pantalla anuncie el cambio. */
export function PageTitle({ children, text }: { children?: ReactNode; text: string }) {
  const heading = useRef<HTMLHeadingElement>(null);
  const { pathname } = useLocation();
  useEffect(() => {
    document.title = `${text} · ContractGuard`;
  }, [text]);
  useEffect(() => {
    if (previousPath !== undefined && previousPath !== pathname) heading.current?.focus();
    previousPath = pathname;
  }, [pathname]);
  return <h1 ref={heading} tabIndex={-1}>{children ?? text}</h1>;
}

/** Enlace que conserva el proyecto elegido. */
export function ScopedLink({ to, children }: { to: string; children: ReactNode }) {
  return <Link to={{ pathname: to, search: useScopeSearch() }}>{children}</Link>;
}

interface QueryLike<T> {
  data: T | undefined;
  error: Error | null;
  isFetching: boolean;
  refetch(): unknown;
}

/** Distingue carga, error y datos. Si falla una actualización, conserva lo que ya se mostraba. */
export function Loaded<T>({ query, name, children }: {
  query: QueryLike<T>; name: string; children: (data: T) => ReactNode;
}) {
  const { data, error, isFetching, refetch } = query;
  return (
    <>
      {error && (
        <div className="notice error" role="alert">
          <p><strong>No se pudieron cargar {name}.</strong> {error.message}</p>
          <button type="button" disabled={isFetching} onClick={() => refetch()}>
            {isFetching ? 'Reintentando…' : 'Reintentar'}
          </button>
        </div>
      )}
      {data !== undefined ? children(data)
        : !error && <p className="loading" role="status">Cargando {name}…</p>}
    </>
  );
}

export const Empty = ({ children }: { children: ReactNode }) => <p className="empty">{children}</p>;

type Tone = 'good' | 'warning' | 'critical' | 'neutral';
const shapes: Record<Tone, ReactNode> = {
  good: <path d="M4 8.5 7 11.5 12.5 5" fill="none" strokeWidth="2" />,
  warning: <path d="M8 3.5v5.5M8 11.5v1.5" fill="none" strokeWidth="2" />,
  critical: <path d="m4.5 4.5 7 7m0-7-7 7" fill="none" strokeWidth="2" />,
  neutral: <path d="M4 8h8" fill="none" strokeWidth="2" />,
};

/** El icono y el texto comunican lo mismo que el color. */
export function Badge({ tone, children }: { tone: Tone; children: ReactNode }) {
  return (
    <span className={`badge ${tone}`}>
      <svg viewBox="0 0 16 16" aria-hidden="true">{shapes[tone]}</svg>
      {children}
    </span>
  );
}

const decisionTones: Record<Decision, Tone> = { PASSED: 'good', WARNING: 'warning', BLOCKED: 'critical' };
const severityTones: Record<Severity, Tone> = { COMPATIBLE: 'good', WARNING: 'warning', BREAKING: 'critical' };
const statusTones: Record<ServiceStatus, Tone> = { ACTIVE: 'good', DEVELOPMENT: 'neutral', RETIRED: 'neutral' };

export const DecisionBadge = ({ value }: { value: Decision }) =>
  <Badge tone={decisionTones[value]}>{decisions[value]}</Badge>;
export const SeverityBadge = ({ value }: { value: Severity }) =>
  <Badge tone={severityTones[value]}>{severities[value]}</Badge>;
export const ServiceStatusBadge = ({ value }: { value: ServiceStatus }) =>
  <Badge tone={statusTones[value]}>{serviceStatuses[value]}</Badge>;

export function OutcomeBadge({ status, decision }: { status: AnalysisStatus; decision: Decision | null }) {
  if (decision) return <DecisionBadge value={decision} />;
  if (status === 'COMPLETED') return null;
  return <Badge tone={status === 'PENDING' ? 'neutral' : 'critical'}>{analysisStatuses[status]}</Badge>;
}

export function Table({ caption, head, children }: { caption: string; head: string[]; children: ReactNode }) {
  return (
    // Con foco propio, una tabla ancha puede desplazarse con el teclado.
    <div className="table" role="group" aria-label={caption} tabIndex={0}>
      <table>
        <caption className="visually-hidden">{caption}</caption>
        <thead><tr>{head.map((title) => <th key={title} scope="col">{title}</th>)}</tr></thead>
        <tbody>{children}</tbody>
      </table>
    </div>
  );
}

export const Operation = ({ method, path }: { method: string; path: string }) =>
  <code>{method} {path}</code>;
