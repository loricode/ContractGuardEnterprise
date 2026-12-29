import { useState } from 'react';
import type { Comparison, Severity } from './api';
import { Empty, Operation, SeverityBadge, Table } from './components';
import { severities } from './labels';

const ORDER: Severity[] = ['BREAKING', 'WARNING', 'COMPATIBLE'];
const PAGE = 100;

/** Cambios filtrables por severidad, primero los más graves. */
export function Changes({ comparison }: { comparison: Comparison }) {
  const [filter, setFilter] = useState<Severity>();
  const [limit, setLimit] = useState(PAGE);
  const { changes, possibleRenames } = comparison;
  if (changes.length === 0) {
    return <Empty>No hay cambios de contrato.</Empty>;
  }
  const count = (severity: Severity) => changes.filter((change) => change.severity === severity).length;
  const shown = ORDER.filter((severity) => !filter || filter === severity)
    .flatMap((severity) => changes.filter((change) => change.severity === severity));
  const choose = (severity?: Severity) => {
    setFilter(severity);
    setLimit(PAGE);
  };
  return (
    <>
      <div className="segments" role="group" aria-label="Filtrar por severidad">
        <button type="button" aria-pressed={!filter} onClick={() => choose()}>Todos ({changes.length})</button>
        {ORDER.map((severity) => (
          <button
            key={severity}
            type="button"
            aria-pressed={filter === severity}
            disabled={count(severity) === 0}
            onClick={() => choose(severity)}
          >
            {severities[severity]} ({count(severity)})
          </button>
        ))}
      </div>
      <Table caption="Cambios del contrato" head={['Severidad', 'Operación', 'Ubicación', 'Antes', 'Después', 'Explicación']}>
        {shown.slice(0, limit).map((change, index) => (
          <tr key={index}>
            <td><SeverityBadge value={change.severity} /></td>
            <td><Operation method={change.method} path={change.path} /></td>
            <td><code>{change.location}</code></td>
            <td>{change.previous === null ? '—' : <code>{change.previous}</code>}</td>
            <td>{change.current === null ? '—' : <code>{change.current}</code>}</td>
            <td className="prose">{change.explanation}</td>
          </tr>
        ))}
      </Table>
      {shown.length > limit && (
        <button type="button" onClick={() => setLimit(limit + PAGE)}>
          Mostrar más ({shown.length - limit} restantes)
        </button>
      )}
      {possibleRenames.length > 0 && (
        <div className="notice">
          <p><strong>Posibles cambios de nombre.</strong> Es solo una pista: no modifica la severidad.</p>
          <ul>
            {possibleRenames.map((rename, index) => (
              <li key={index}>
                <Operation method={rename.method} path={rename.path} />: <code>{rename.from}</code> → <code>{rename.to}</code>
                {rename.typeChanged && ', y también cambia de tipo'}
              </li>
            ))}
          </ul>
        </div>
      )}
    </>
  );
}
