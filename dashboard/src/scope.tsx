import type { ReactNode } from 'react';
import { useSearchParams } from 'react-router';
import type { Project } from './api';
import { Loaded } from './components';
import { useProjects } from './queries';

export interface Scope {
  projects: Project[];
  /** Sin valor cuando se ven todos los proyectos. */
  project?: Project;
  /** Vacío significa todos. */
  projectIds: string[];
  includes(projectId: string): boolean;
}

/** El ámbito vive en la dirección: puede compartirse y se conserva al navegar. */
export function resolveScope(projects: Project[], params: URLSearchParams): Scope {
  const project = projects.find(({ id }) => id === params.get('project'));
  const projectIds = !project ? []
    : params.get('related') === '1' ? [project.id, ...project.relatedProjectIds] : [project.id];
  return { projects, project, projectIds, includes: (id) => projectIds.length === 0 || projectIds.includes(id) };
}

/** Parámetros que conservan los enlaces entre páginas. */
export function useScopeSearch(): string {
  const [params] = useSearchParams();
  const kept = new URLSearchParams();
  for (const name of ['project', 'related']) {
    const value = params.get(name);
    if (value) kept.set(name, value);
  }
  return kept.size ? `?${kept}` : '';
}

export function Scoped({ children }: { children: (scope: Scope) => ReactNode }) {
  const [params, setParams] = useSearchParams();
  const projects = useProjects();
  return (
    <Loaded query={projects} name="los proyectos">
      {(list) => {
        const scope = resolveScope(list, params);
        const update = (project: string, related: boolean) => setParams((current) => {
          const next = new URLSearchParams(current);
          next.delete('project');
          next.delete('related');
          if (project) next.set('project', project);
          if (project && related) next.set('related', '1');
          return next;
        });
        const related = params.get('related') === '1';
        return (
          <>
            <div className="filters" role="group" aria-label="Proyectos mostrados">
              <label>
                Proyecto
                <select value={scope.project?.id ?? ''} onChange={(e) => update(e.target.value, related)}>
                  <option value="">Todos los proyectos</option>
                  {list.map((project) => <option key={project.id} value={project.id}>{project.name}</option>)}
                </select>
              </label>
              {scope.project && (
                <label className="check">
                  <input
                    type="checkbox"
                    checked={related}
                    disabled={scope.project.relatedProjectIds.length === 0}
                    onChange={(e) => update(scope.project!.id, e.target.checked)}
                  />
                  {scope.project.relatedProjectIds.length
                    ? 'Incluir proyectos relacionados' : 'No tiene proyectos relacionados'}
                </label>
              )}
            </div>
            {children(scope)}
          </>
        );
      }}
    </Loaded>
  );
}
