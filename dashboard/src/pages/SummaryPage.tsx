import { useState } from 'react';
import type { Compatibility, Week } from '../api';
import { Empty, Loaded, PageTitle, ScopedLink, Table } from '../components';
import { formatDay, levels, plural } from '../labels';
import { useCompatibility, useConnections } from '../queries';
import { Scoped, type Scope } from '../scope';

export function SummaryPage() {
  return (
    <>
      <PageTitle text="Compatibilidad" />
      <Scoped>{(scope) => <Summary scope={scope} />}</Scoped>
    </>
  );
}

function Summary({ scope }: { scope: Scope }) {
  const compatibility = useCompatibility(scope.projectIds);
  return (
    <>
      <Loaded query={compatibility} name="las métricas">{(data) => <Metrics data={data} />}</Loaded>
      {scope.project && <ProjectPanel scope={scope} />}
    </>
  );
}

function Metrics({ data }: { data: Compatibility }) {
  const decided = data.passed + data.warning + data.blocked;
  if (data.compatibilityPercentage === null) {
    return (
      <Empty>
        No hay datos de los últimos 30 días: ningún análisis ha terminado con una decisión.
        {data.undecided > 0 && ` Hay ${plural(data.undecided, 'análisis', 'análisis')} sin decisión.`}
      </Empty>
    );
  }
  return (
    <>
      <section className="headline" aria-label="Resumen de los últimos 30 días">
        <div className="hero">
          <strong>{data.compatibilityPercentage} %</strong>
          <span>de {plural(decided, 'análisis', 'análisis')} sin cambios incompatibles en los últimos 30 días</span>
        </div>
        <dl className="stats">
          <div><dt>Aprobados</dt><dd>{data.passed}</dd></div>
          <div><dt>Con advertencias</dt><dd>{data.warning}</dd></div>
          <div><dt>Bloqueados</dt><dd>{data.blocked}</dd></div>
          <div><dt>Sin decisión</dt><dd>{data.undecided}</dd></div>
        </dl>
      </section>
      <div className="columns">
        <section aria-labelledby="weeks">
          <h2 id="weeks">Compatibilidad por semana</h2>
          <WeeklyChart weeks={data.weeks} />
        </section>
        <section aria-labelledby="riskiest">
          <h2 id="riskiest">Servicios con mayor riesgo</h2>
          {data.riskiestServices.length === 0 ? <Empty>Ningún análisis del periodo tiene riesgo.</Empty> : (
            <ol className="ranking">
              {data.riskiestServices.map((risky) => (
                <li key={risky.serviceId}>
                  <ScopedLink to={`/analyses/${risky.analysisId}`}>{risky.service}</ScopedLink>
                  <span>{risky.riskScore}/100 · {levels[risky.riskLevel]}</span>
                </li>
              ))}
            </ol>
          )}
        </section>
      </div>
    </>
  );
}

const describe = (week: Week) => week.compatibilityPercentage === null ? 'Sin análisis'
  : `${week.compatibilityPercentage} % compatible: ${week.withBreaking} de ${plural(week.analyses, 'análisis', 'análisis')} con cambios incompatibles`;

function WeeklyChart({ weeks }: { weeks: Week[] }) {
  const [active, setActive] = useState<number>();
  return (
    <>
      <div className="chart" role="group" aria-label="Porcentaje de análisis sin cambios incompatibles por semana">
        <div className="axis" aria-hidden="true"><span>100 %</span><span>50 %</span><span>0 %</span></div>
        <div className="plot">
          {weeks.map((week, index) => (
            <div
              key={week.start}
              className="column"
              role="img"
              tabIndex={0}
              aria-label={`Semana del ${formatDay(week.start)}. ${describe(week)}`}
              onMouseEnter={() => setActive(index)}
              onMouseLeave={() => setActive(undefined)}
              onFocus={() => setActive(index)}
              onBlur={() => setActive(undefined)}
            >
              <div className="bar-area">
                {week.compatibilityPercentage === null ? <span className="bar-label">Sin datos</span> : (
                  <>
                    <span className="bar-label">{week.compatibilityPercentage} %</span>
                    <div className="bar" style={{ height: `${week.compatibilityPercentage * 0.86}%` }} />
                  </>
                )}
              </div>
              <span className="tick">{formatDay(week.start)}</span>
              {active === index && <div className="tooltip" aria-hidden="true">{describe(week)}</div>}
            </div>
          ))}
        </div>
      </div>
      <details>
        <summary>Ver como tabla</summary>
        <Table caption="Compatibilidad por semana" head={['Semana del', 'Análisis', 'Con cambios incompatibles', 'Compatibilidad']}>
          {weeks.map((week) => (
            <tr key={week.start}>
              <td>{formatDay(week.start)}</td>
              <td>{week.analyses}</td>
              <td>{week.withBreaking}</td>
              <td>{week.compatibilityPercentage === null ? 'Sin datos' : `${week.compatibilityPercentage} %`}</td>
            </tr>
          ))}
        </Table>
      </details>
    </>
  );
}

function ProjectPanel({ scope }: { scope: Scope }) {
  const connections = useConnections();
  const project = scope.project!;
  const related = scope.projects.filter(({ id }) => project.relatedProjectIds.includes(id));
  return (
    <section aria-labelledby="project">
      <h2 id="project">Proyecto {project.name}</h2>
      {project.description && <p>{project.description}</p>}
      <dl className="facts">
        <div>
          <dt>Proyectos relacionados</dt>
          <dd>{related.map(({ name }) => name).join(', ') || 'Ninguno'}</dd>
        </div>
        <div>
          <dt>Conexión de GitHub</dt>
          <dd>
            {!project.githubConnectionId ? 'Sin conexión' : (
              <Loaded query={connections} name="las conexiones">
                {(list) => list.find(({ id }) => id === project.githubConnectionId)?.name ?? 'Desconocida'}
              </Loaded>
            )}
          </dd>
        </div>
      </dl>
    </section>
  );
}
