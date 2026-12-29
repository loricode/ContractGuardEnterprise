import { useState } from 'react';
import { useParams } from 'react-router';
import type { Dependency, Service } from '../api';
import { Empty, Loaded, Operation, PageTitle, ScopedLink, ServiceStatusBadge, Table } from '../components';
import { criticalities, formatDateTime, shortSha } from '../labels';
import { useContract, useDependencies, useProjects, useRevisions, useServices } from '../queries';
import { History } from './HistoryPage';

export function ServicePage() {
  const { id = '' } = useParams();
  const services = useServices();
  return (
    <Loaded query={services} name="los datos del servicio">
      {(all) => {
        const service = all.find((candidate) => candidate.id === id);
        return service ? <Detail key={id} service={service} services={all} /> : (
          <>
            <PageTitle text="Servicio no encontrado" />
            <Empty>No existe ningún servicio con esta dirección. <ScopedLink to="/services">Ver todos</ScopedLink></Empty>
          </>
        );
      }}
    </Loaded>
  );
}

function Detail({ service, services }: { service: Service; services: Service[] }) {
  const projects = useProjects();
  const dependencies = useDependencies();
  const names = new Map(services.map(({ id, name }) => [id, name]));
  return (
    <>
      <PageTitle text={service.name} />
      <dl className="facts">
        <div>
          <dt>Proyecto</dt>
          <dd>
            <Loaded query={projects} name="los proyectos">
              {(list) => list.find(({ id }) => id === service.projectId)?.name}
            </Loaded>
          </dd>
        </div>
        <div><dt>Estado</dt><dd><ServiceStatusBadge value={service.status} /></dd></div>
        <div><dt>Criticidad</dt><dd>{criticalities[service.criticality]}</dd></div>
        <div><dt>Equipo propietario</dt><dd>{service.ownerTeam}</dd></div>
        <div>
          <dt>Contrato</dt>
          <dd>{service.repository ? <code>{service.repository}: {service.contractPath}</code> : 'Sin repositorio'}</dd>
        </div>
      </dl>
      <Loaded query={dependencies} name="las dependencias">
        {(all) => (
          <>
            <Uses
              title="Consumidores" empty="Ningún servicio declara usarlo." names={names} other="consumerId"
              uses={all.filter(({ providerId }) => providerId === service.id)}
            />
            <Uses
              title="Proveedores" empty="No declara usar otros servicios." names={names} other="providerId"
              uses={all.filter(({ consumerId }) => consumerId === service.id)}
            />
          </>
        )}
      </Loaded>
      <Revisions serviceId={service.id} />
      <section aria-labelledby="analyses">
        <h2 id="analyses">Análisis</h2>
        <History filter={{ serviceId: service.id }} />
      </section>
    </>
  );
}

function Uses({ title, empty, uses, names, other }: {
  title: string; empty: string; uses: Dependency[]; names: Map<string, string>; other: 'consumerId' | 'providerId';
}) {
  return (
    <section aria-labelledby={other}>
      <h2 id={other}>{title}</h2>
      {uses.length === 0 ? <Empty>{empty}</Empty> : (
        <Table caption={title} head={['Servicio', 'Operación', 'Campos usados', 'Suite de pruebas']}>
          {uses.map((use) => (
            <tr key={`${use[other]} ${use.method} ${use.path}`}>
              <th scope="row"><ScopedLink to={`/services/${use[other]}`}>{names.get(use[other])}</ScopedLink></th>
              <td><Operation method={use.method} path={use.path} /></td>
              <td>{use.fields.length ? <code>{use.fields.join(', ')}</code> : 'No declarados'}</td>
              <td>{use.testSuite ?? '—'}</td>
            </tr>
          ))}
        </Table>
      )}
    </section>
  );
}

function Revisions({ serviceId }: { serviceId: string }) {
  const revisions = useRevisions(serviceId);
  const [open, setOpen] = useState<number>();
  return (
    <section aria-labelledby="revisions">
      <h2 id="revisions">Revisiones del contrato</h2>
      <Loaded query={revisions} name="las revisiones">
        {(list) => list.length === 0 ? <Empty>Todavía no tiene un contrato publicado.</Empty> : (
          <>
            <Table caption="Revisiones del contrato" head={['Revisión', 'Versión declarada', 'Commit', 'Publicada', 'Contrato']}>
              {list.map((revision, index) => (
                <tr key={revision.number}>
                  <th scope="row">{revision.number}{index === 0 && ' (vigente)'}</th>
                  <td>{revision.declaredVersion}</td>
                  <td>{revision.commitSha ? <code>{shortSha(revision.commitSha)}</code> : '—'}</td>
                  <td>{formatDateTime(revision.createdAt)}</td>
                  <td>
                    <button
                      type="button"
                      aria-expanded={open === revision.number}
                      aria-label={`Ver el contrato de la revisión ${revision.number}`}
                      onClick={() => setOpen(open === revision.number ? undefined : revision.number)}
                    >
                      {open === revision.number ? 'Ocultar' : 'Ver'}
                    </button>
                  </td>
                </tr>
              ))}
            </Table>
            {open !== undefined && <Contract key={open} serviceId={serviceId} number={open} />}
          </>
        )}
      </Loaded>
    </section>
  );
}

function Contract({ serviceId, number }: { serviceId: string; number: number }) {
  const contract = useContract(serviceId, number);
  return (
    <Loaded query={contract} name="los datos del contrato">
      {({ content }) => (
        <pre className="contract" role="region" tabIndex={0} aria-label={`Contrato de la revisión ${number}`}>{content}</pre>
      )}
    </Loaded>
  );
}
