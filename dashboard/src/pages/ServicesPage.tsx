import { useState } from 'react';
import { Empty, Loaded, PageTitle, ScopedLink, ServiceStatusBadge, Table } from '../components';
import { criticalities, plural } from '../labels';
import { useServices } from '../queries';
import { Scoped, type Scope } from '../scope';

export function ServicesPage() {
  return (
    <>
      <PageTitle text="Servicios" />
      <Scoped>{(scope) => <Catalogue scope={scope} />}</Scoped>
    </>
  );
}

/** Sin distinguir mayúsculas ni tildes. */
const simplify = (text: string) => text.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();

function Catalogue({ scope }: { scope: Scope }) {
  const services = useServices();
  const [search, setSearch] = useState('');
  const projectName = new Map(scope.projects.map(({ id, name }) => [id, name]));
  return (
    <Loaded query={services} name="los servicios">
      {(all) => {
        const inScope = all.filter(({ projectId }) => scope.includes(projectId));
        const words = simplify(search).split(/\s+/).filter(Boolean);
        const found = inScope.filter((service) => {
          const text = simplify([service.name, service.ownerTeam, service.repository,
            projectName.get(service.projectId)].join(' '));
          return words.every((word) => text.includes(word));
        });
        if (inScope.length === 0) return <Empty>Todavía no hay servicios registrados.</Empty>;
        return (
          <>
            <label className="search">
              Buscar por nombre, equipo, repositorio o proyecto
              <input type="search" value={search} onChange={(event) => setSearch(event.target.value)} />
            </label>
            <p role="status" className="count">{plural(found.length, 'servicio', 'servicios')}</p>
            {found.length === 0 ? <Empty>Ningún servicio coincide con la búsqueda.</Empty> : (
              <Table caption="Servicios" head={['Servicio', 'Proyecto', 'Estado', 'Criticidad', 'Equipo', 'Repositorio']}>
                {found.map((service) => (
                  <tr key={service.id}>
                    <th scope="row"><ScopedLink to={`/services/${service.id}`}>{service.name}</ScopedLink></th>
                    <td>{projectName.get(service.projectId)}</td>
                    <td><ServiceStatusBadge value={service.status} /></td>
                    <td>{criticalities[service.criticality]}</td>
                    <td>{service.ownerTeam}</td>
                    <td>{service.repository ? <code>{service.repository}</code> : '—'}</td>
                  </tr>
                ))}
              </Table>
            )}
          </>
        );
      }}
    </Loaded>
  );
}
