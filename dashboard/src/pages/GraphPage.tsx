import { useSearchParams } from 'react-router';
import type { Service } from '../api';
import { Empty, Loaded, Operation, PageTitle, ScopedLink, ServiceStatusBadge, Table } from '../components';
import { layout, toEdges, type Edge } from '../graph';
import { criticalities, plural, serviceStatuses } from '../labels';
import { useDependencies, useServices } from '../queries';
import { Scoped, type Scope } from '../scope';

const NODE = { width: 176, height: 56, gapX: 60, gapY: 22 };

export function GraphPage() {
  return (
    <>
      <PageTitle text="Dependencias" />
      <Scoped>{(scope) => <Dependencies scope={scope} />}</Scoped>
    </>
  );
}

function Dependencies({ scope }: { scope: Scope }) {
  const services = useServices();
  const dependencies = useDependencies();
  return (
    <Loaded query={services} name="los servicios">
      {(all) => (
        <Loaded query={dependencies} name="las dependencias">
          {(uses) => {
            const shown = all.filter(({ projectId }) => scope.includes(projectId));
            const ids = new Set(shown.map(({ id }) => id));
            const touching = toEdges(uses).filter((e) => ids.has(e.consumerId) || ids.has(e.providerId));
            const edges = touching.filter((e) => ids.has(e.consumerId) && ids.has(e.providerId));
            return shown.length === 0 ? <Empty>Todavía no hay servicios registrados.</Empty>
              : <Explorer scope={scope} services={shown} edges={edges} hidden={touching.length - edges.length} />;
          }}
        </Loaded>
      )}
    </Loaded>
  );
}

function Explorer({ scope, services, edges, hidden }: {
  scope: Scope; services: Service[]; edges: Edge[]; hidden: number;
}) {
  const [params, setParams] = useSearchParams();
  const byId = new Map(services.map((service) => [service.id, service]));
  const selected = byId.get(params.get('service') ?? '');
  const projectName = (id: string) => scope.projects.find((project) => project.id === id)?.name ?? '';
  const select = (id: string) => setParams((current) => {
    const next = new URLSearchParams(current);
    if (current.get('service') === id) next.delete('service');
    else next.set('service', id);
    return next;
  }, { replace: true });

  const consumers = new Set(edges.filter((e) => e.providerId === selected?.id).map((e) => e.consumerId));
  const providers = new Set(edges.filter((e) => e.consumerId === selected?.id).map((e) => e.providerId));
  const roleOf = (id: string) => !selected ? undefined : id === selected.id ? 'Seleccionado'
    : consumers.has(id) && providers.has(id) ? 'Consumidor y proveedor'
      : consumers.has(id) ? 'Consumidor' : providers.has(id) ? 'Proveedor' : undefined;
  const node = (service: Service) => {
    const role = roleOf(service.id);
    return (
      <button
        type="button"
        className={`node ${!selected || role ? '' : 'dimmed'}`}
        aria-pressed={selected?.id === service.id}
        onClick={() => select(service.id)}
      >
        <strong title={service.name}>{service.name}</strong>
        <span>{role ? `${role} · ` : ''}{projectName(service.projectId)}</span>
        {service.status !== 'ACTIVE' && <span className="visually-hidden">, {serviceStatuses[service.status]}</span>}
      </button>
    );
  };

  const connected = new Set(edges.flatMap((e) => [e.consumerId, e.providerId]));
  const inGraph = services.filter(({ id }) => connected.has(id));
  const isolated = services.filter(({ id }) => !connected.has(id));
  const positions = layout(inGraph.map(({ id }) => id), edges);
  const x = (id: string) => positions.get(id)!.column * (NODE.width + NODE.gapX);
  const y = (id: string) => positions.get(id)!.row * (NODE.height + NODE.gapY);
  const width = Math.max(0, ...inGraph.map(({ id }) => x(id) + NODE.width));
  const height = Math.max(0, ...inGraph.map(({ id }) => y(id) + NODE.height));

  return (
    <>
      {hidden > 0 && (
        <p className="notice">
          {plural(hidden, 'dependencia', 'dependencias')} con servicios de otros proyectos no se {hidden === 1 ? 'muestra' : 'muestran'}.
          Incluye los proyectos relacionados o elige todos para {hidden === 1 ? 'verla' : 'verlas'}.
        </p>
      )}
      <div className={selected ? 'with-panel' : undefined}>
        <section aria-labelledby="graph">
          <h2 id="graph">Grafo</h2>
          {edges.length === 0 ? <Empty>No hay dependencias entre estos servicios.</Empty> : (
            <>
              <p className="hint">Cada flecha va del consumidor al proveedor. Elige un servicio para destacar los que usa y los que lo usan.</p>
              <div className="graph" role="region" aria-label="Grafo de dependencias" tabIndex={0}>
                <div className="canvas" style={{ width, height }}>
                  <svg width={width} height={height} aria-hidden="true">
                    <defs>
                      {['', '-active'].map((kind) => (
                        <marker key={kind} id={`arrow${kind}`} viewBox="0 0 8 8" refX="7" refY="4" markerWidth="8" markerHeight="8" markerUnits="userSpaceOnUse" orient="auto-start-reverse">
                          <path d="M0 0 8 4 0 8z" className={`arrow${kind}`} />
                        </marker>
                      ))}
                    </defs>
                    {edges.map((edge) => {
                      const active = selected && [edge.consumerId, edge.providerId].includes(selected.id);
                      return (
                        <path
                          key={`${edge.consumerId} ${edge.providerId}`}
                          className={active ? 'edge active' : selected ? 'edge dimmed' : 'edge'}
                          markerEnd={`url(#arrow${active ? '-active' : ''})`}
                          d={curve(x(edge.consumerId), y(edge.consumerId), x(edge.providerId), y(edge.providerId))}
                        />
                      );
                    })}
                  </svg>
                  <ul>
                    {inGraph.map((service) => (
                      <li key={service.id} style={{ left: x(service.id), top: y(service.id), width: NODE.width, height: NODE.height }}>
                        {node(service)}
                      </li>
                    ))}
                  </ul>
                </div>
              </div>
            </>
          )}
          {isolated.length > 0 && (
            <>
              <h3>Sin dependencias en esta vista</h3>
              <ul className="isolated">{isolated.map((service) => <li key={service.id}>{node(service)}</li>)}</ul>
            </>
          )}
        </section>
        {selected && (
          <aside aria-label={`Detalle de ${selected.name}`} className="panel">
            <h2>{selected.name}</h2>
            <dl className="facts stacked">
              <div><dt>Proyecto</dt><dd>{projectName(selected.projectId)}</dd></div>
              <div><dt>Estado</dt><dd><ServiceStatusBadge value={selected.status} /></dd></div>
              <div><dt>Criticidad</dt><dd>{criticalities[selected.criticality]}</dd></div>
              <div><dt>Equipo</dt><dd>{selected.ownerTeam}</dd></div>
              <div><dt>Lo usan</dt><dd>{listNames(consumers, byId)}</dd></div>
              <div><dt>Usa</dt><dd>{listNames(providers, byId)}</dd></div>
            </dl>
            <ScopedLink to={`/services/${selected.id}`}>Ver el servicio completo</ScopedLink>
          </aside>
        )}
      </div>
      {edges.length > 0 && (
        <section aria-labelledby="list">
          <h2 id="list">Lista</h2>
          <Table caption="Lista de dependencias" head={['Consumidor', 'Proveedor', 'Operaciones']}>
            {edges.map((edge) => (
              <tr key={`${edge.consumerId} ${edge.providerId}`}>
                <th scope="row"><ScopedLink to={`/services/${edge.consumerId}`}>{byId.get(edge.consumerId)!.name}</ScopedLink></th>
                <td><ScopedLink to={`/services/${edge.providerId}`}>{byId.get(edge.providerId)!.name}</ScopedLink></td>
                <td>
                  <ul className="plain">
                    {edge.uses.map((use) => (
                      <li key={`${use.method} ${use.path}`}><Operation method={use.method} path={use.path} /></li>
                    ))}
                  </ul>
                </td>
              </tr>
            ))}
          </Table>
        </section>
      )}
    </>
  );
}

const listNames = (ids: Set<string>, services: Map<string, Service>) =>
  [...ids].map((id) => services.get(id)!.name).sort().join(', ') || 'Ninguno';

/** Sale por la derecha del consumidor y entra por la izquierda del proveedor. */
function curve(fromX: number, fromY: number, toX: number, toY: number): string {
  const startX = fromX + NODE.width;
  const startY = fromY + NODE.height / 2;
  const endX = toX - 2;
  const endY = toY + NODE.height / 2;
  // La dependencia que cierra un ciclo vuelve hacia la izquierda y necesita más recorrido.
  const bend = endX > startX ? (endX - startX) / 2 : NODE.gapX * 0.8;
  return `M${startX} ${startY}C${startX + bend} ${startY} ${endX - bend} ${endY} ${endX} ${endY}`;
}
