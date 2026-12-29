import { useMutation } from '@tanstack/react-query';
import { useState, type FormEvent } from 'react';
import { ApiError, compareContracts } from '../api';
import { Changes } from '../changes';
import { PageTitle, SeverityBadge } from '../components';

const MAX_BYTES = 1024 * 1024;

export function LabPage() {
  const [base, setBase] = useState('');
  const [head, setHead] = useState('');
  const comparison = useMutation({ mutationFn: () => compareContracts(base, head) });
  const problem = comparison.error instanceof ApiError ? comparison.error.problem : undefined;
  const explained = Boolean(problem?.baseErrors?.length || problem?.headErrors?.length);

  // Un resultado no debe quedar junto a un texto distinto del que se comparó.
  const edit = (change: (text: string) => void) => (text: string) => {
    change(text);
    comparison.reset();
  };
  const submit = (event: FormEvent) => {
    event.preventDefault();
    comparison.mutate();
  };
  return (
    <>
      <PageTitle text="Laboratorio de contratos" />
      <p>Compara dos contratos OpenAPI 3.0 o 3.1 en YAML o JSON. No se guarda nada.</p>
      <form onSubmit={submit}>
        <div className="columns">
          <ContractInput id="base" title="Contrato actual" value={base} onChange={edit(setBase)} errors={problem?.baseErrors} />
          <ContractInput id="head" title="Contrato propuesto" value={head} onChange={edit(setHead)} errors={problem?.headErrors} />
        </div>
        <button type="submit" className="primary" disabled={!base.trim() || !head.trim() || comparison.isPending}>
          {comparison.isPending ? 'Comparando…' : 'Comparar'}
        </button>
      </form>
      <div aria-live="polite">
        {comparison.error && (
          <p className="notice error" role="alert">
            {explained ? 'Hay contratos no válidos. Revisa los errores indicados en cada uno.' : comparison.error.message}
          </p>
        )}
        {comparison.data && (
          <section aria-labelledby="result">
            <h2 id="result">Resultado</h2>
            <p>Severidad máxima: <SeverityBadge value={comparison.data.severity} /></p>
            <Changes comparison={comparison.data} />
          </section>
        )}
      </div>
    </>
  );
}

function ContractInput({ id, title, value, onChange, errors = [] }: {
  id: string; title: string; value: string; onChange(text: string): void; errors?: string[];
}) {
  const [fileError, setFileError] = useState('');
  const load = async (file: File | undefined) => {
    if (!file) return;
    if (file.size > MAX_BYTES) {
      setFileError(`${file.name} supera el máximo de 1 MB.`);
      return;
    }
    try {
      onChange(await file.text());
      setFileError('');
    } catch {
      setFileError(`No se pudo leer ${file.name}.`);
    }
  };
  const all = fileError ? [fileError, ...errors] : errors;
  return (
    <div className="contract-input">
      <label htmlFor={id}>{title}</label>
      <textarea
        id={id}
        value={value}
        spellCheck={false}
        placeholder="openapi: 3.0.3"
        aria-invalid={all.length > 0}
        aria-describedby={all.length ? `${id}-errors` : undefined}
        onChange={(event) => onChange(event.target.value)}
      />
      <label className="file">
        Cargar {title.toLowerCase()} desde un archivo
        <input
          type="file"
          accept=".yaml,.yml,.json"
          onChange={(event) => {
            void load(event.target.files?.[0]);
            event.target.value = ''; // permite volver a elegir el mismo archivo
          }}
        />
      </label>
      {all.length > 0 && (
        <ul id={`${id}-errors`} className="field-errors">{all.map((error, index) => <li key={index}>{error}</li>)}</ul>
      )}
    </div>
  );
}
