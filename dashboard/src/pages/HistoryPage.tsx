import { useSearchParams } from 'react-router';
import type { Decision } from '../api';
import { Empty, Loaded, OutcomeBadge, PageTitle, ScopedLink, Table } from '../components';
import { decisions, formatDateTime, levels, shortSha } from '../labels';
import { useHistory } from '../queries';
import { Scoped } from '../scope';

export function HistoryPage() {
  const [params, setParams] = useSearchParams();
  const requested = params.get('decision');
  const decision = requested && requested in decisions ? (requested as Decision) : undefined;
  return (
    <>
      <PageTitle text="Análisis" />
      <Scoped>
        {(scope) => (
          <>
            <div className="filters">
              <label>
                Decisión
                <select
                  value={decision ?? ''}
                  onChange={(event) => setParams((current) => {
                    const next = new URLSearchParams(current);
                    if (event.target.value) next.set('decision', event.target.value);
                    else next.delete('decision');
                    return next;
                  })}
                >
                  <option value="">Todas</option>
                  {Object.entries(decisions).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                </select>
              </label>
            </div>
            <History filter={{ projectIds: scope.projectIds, decision }} />
          </>
        )}
      </Scoped>
    </>
  );
}

export function History({ filter }: { filter: Parameters<typeof useHistory>[0] }) {
  const history = useHistory(filter);
  return (
    <Loaded query={history} name="los análisis">
      {({ pages }) => {
        const analyses = pages.flat();
        if (analyses.length === 0) return <Empty>No hay análisis que mostrar.</Empty>;
        return (
          <>
            <Table caption="Análisis de Pull Requests" head={['Pull Request', 'Resultado', 'Riesgo', 'Commit', 'Fecha']}>
              {analyses.map((analysis) => (
                <tr key={analysis.id}>
                  <th scope="row">
                    <ScopedLink to={`/analyses/${analysis.id}`}>{analysis.service} #{analysis.pullRequest}</ScopedLink>
                  </th>
                  <td><OutcomeBadge status={analysis.status} decision={analysis.decision} /></td>
                  <td>{analysis.riskLevel ? `${analysis.riskScore}/100 · ${levels[analysis.riskLevel]}` : '—'}</td>
                  <td><code>{shortSha(analysis.headSha)}</code></td>
                  <td>{formatDateTime(analysis.createdAt)}</td>
                </tr>
              ))}
            </Table>
            {history.hasNextPage && (
              <button type="button" disabled={history.isFetchingNextPage} onClick={() => history.fetchNextPage()}>
                {history.isFetchingNextPage ? 'Cargando…' : 'Mostrar anteriores'}
              </button>
            )}
          </>
        );
      }}
    </Loaded>
  );
}
