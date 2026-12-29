import { useParams } from 'react-router';
import type { Analysis, Report } from '../api';
import { Changes } from '../changes';
import {
  Empty, Loaded, Operation, OutcomeBadge, PageTitle, ScopedLink, ServiceStatusBadge, Table,
} from '../components';
import { criticalities, factorName, formatDateTime, impactKinds, inSpanish, levels, shortSha } from '../labels';
import { useAnalysis } from '../queries';

export function AnalysisPage() {
  const { id = '' } = useParams();
  const analysis = useAnalysis(id);
  return (
    <>
      <PageTitle text={analysis.data ? `${analysis.data.service} #${analysis.data.pullRequest}` : 'Análisis'} />
      <Loaded query={analysis} name="los datos del análisis">{(data) => <Detail key={id} analysis={data} />}</Loaded>
    </>
  );
}

function Detail({ analysis }: { analysis: Analysis }) {
  const { report } = analysis;
  return (
    <>
      <div className="verdict">
        <OutcomeBadge status={analysis.status} decision={report?.decision ?? null} />
        <p>
          <ScopedLink to={`/services/${analysis.serviceId}`}>Ver el servicio</ScopedLink>
          {' · '}<code>{shortSha(analysis.baseSha)}</code> → <code>{shortSha(analysis.headSha)}</code>
          {' · '}{formatDateTime(analysis.completedAt ?? analysis.createdAt)}
        </p>
      </div>
      {analysis.status === 'PENDING' && (
        <p className="notice" role="status">El análisis está en curso. Esta página se actualiza sola.</p>
      )}
      {analysis.error && (
        <div className="notice error">
          <p><strong>
            {analysis.status === 'INVALID_CONTRACT' ? 'El contrato propuesto no es válido.' : 'El análisis no se completó.'}
          </strong></p>
          <ul>{analysis.error.split('\n').map((line, index) => <li key={index}>{line}</li>)}</ul>
        </div>
      )}
      {report && <ReportView report={report} />}
    </>
  );
}

function ReportView({ report }: { report: Report }) {
  const { risk, affectedServices, recommendedTests } = report;
  return (
    <>
      <div className="columns">
        <section aria-labelledby="reasons">
          <h2 id="reasons">Motivos de la decisión</h2>
          <ul className="reasons">{report.reasons.map((reason, index) => <li key={index}>{reason}</li>)}</ul>
        </section>
        <section aria-labelledby="risk">
          <h2 id="risk">Riesgo: {risk.score}/100, {levels[risk.level].toLowerCase()}</h2>
          {risk.contributions.length === 0 ? <Empty>Sin factores de riesgo.</Empty> : (
            <ul className="factors">
              {risk.contributions.map((part) => (
                <li key={part.factor}>
                  <span>{factorName(part.factor)}</span>
                  <span>{part.points} de {part.maximum}</span>
                  <div className="track" aria-hidden="true">
                    <div style={{ width: `${(100 * part.points) / part.maximum}%` }} />
                  </div>
                  <small>{inSpanish(part.explanation)}</small>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
      <section aria-labelledby="affected">
        <h2 id="affected">Servicios afectados</h2>
        {affectedServices.length === 0 ? <Empty>Ningún servicio registrado resulta afectado.</Empty> : (
          <Table caption="Servicios afectados" head={['Servicio', 'Proyecto', 'Estado', 'Criticidad', 'Impacto', 'Camino', 'Cambios que lo afectan']}>
            {affectedServices.map((affected) => (
              <tr key={affected.service.id}>
                <th scope="row"><ScopedLink to={`/services/${affected.service.id}`}>{affected.service.name}</ScopedLink></th>
                <td>{affected.service.project}</td>
                <td><ServiceStatusBadge value={affected.service.status} /></td>
                <td>{criticalities[affected.service.criticality]}</td>
                <td>{impactKinds[affected.kind]}</td>
                <td>{affected.path.join(' → ')}</td>
                <td>
                  {affected.changes.length === 0 ? 'A través de otro servicio' : (
                    <ul className="plain">
                      {affected.changes.map((change, index) => (
                        <li key={index}><Operation method={change.method} path={change.path} /> <code>{change.location}</code></li>
                      ))}
                    </ul>
                  )}
                </td>
              </tr>
            ))}
          </Table>
        )}
      </section>
      <section aria-labelledby="changes">
        <h2 id="changes">Cambios</h2>
        <Changes comparison={report.comparison} />
      </section>
      <section aria-labelledby="tests">
        <h2 id="tests">Pruebas recomendadas</h2>
        {recommendedTests.length === 0 ? <Empty>No hay pruebas que recomendar.</Empty> : (
          <Table caption="Pruebas recomendadas" head={['Consumidor', 'Operación', 'Suite']}>
            {recommendedTests.map((test, index) => (
              <tr key={index}>
                <th scope="row">{test.consumer}</th>
                <td><Operation method={test.method} path={test.path} /></td>
                <td>{test.suite ?? 'Sin suite registrada'}</td>
              </tr>
            ))}
          </Table>
        )}
      </section>
    </>
  );
}
