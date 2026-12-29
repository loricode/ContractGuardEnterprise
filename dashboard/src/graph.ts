import type { Dependency } from './api';

export interface Edge {
  consumerId: string;
  providerId: string;
  uses: Dependency[];
}

export interface Position {
  column: number;
  row: number;
}

/** Une en una sola flecha todas las operaciones entre dos servicios. */
export function toEdges(dependencies: Dependency[]): Edge[] {
  const edges = new Map<string, Edge>();
  for (const use of dependencies) {
    const key = `${use.consumerId}>${use.providerId}`;
    const edge = edges.get(key);
    if (edge) edge.uses.push(use);
    else edges.set(key, { consumerId: use.consumerId, providerId: use.providerId, uses: [use] });
  }
  return [...edges.values()];
}

/** Coloca cada consumidor a la izquierda de sus proveedores y ordena las columnas para reducir cruces. */
export function layout(ids: string[], edges: Edge[]): Map<string, Position> {
  const providers = new Map(ids.map((id) => [id, [] as string[]]));
  const neighbours = new Map(ids.map((id) => [id, [] as string[]]));
  for (const { consumerId, providerId } of edges) {
    providers.get(consumerId)!.push(providerId);
    neighbours.get(consumerId)!.push(providerId);
    neighbours.get(providerId)!.push(consumerId);
  }

  // Orden topológico; en un ciclo se ignora la dependencia que lo cierra.
  const state = new Map<string, 'visiting' | 'done'>();
  const forward = new Map(ids.map((id) => [id, [] as string[]]));
  const order: string[] = [];
  const visit = (id: string) => {
    state.set(id, 'visiting');
    for (const provider of providers.get(id)!) {
      if (state.get(provider) === 'visiting') continue;
      forward.get(id)!.push(provider);
      if (!state.has(provider)) visit(provider);
    }
    state.set(id, 'done');
    order.unshift(id);
  };
  ids.forEach((id) => state.has(id) || visit(id));

  const column = new Map(ids.map((id) => [id, 0]));
  for (const id of order) {
    for (const provider of forward.get(id)!) {
      column.set(provider, Math.max(column.get(provider)!, column.get(id)! + 1));
    }
  }

  const columns: string[][] = [];
  for (const id of ids) (columns[column.get(id)!] ??= []).push(id);
  const row = new Map<string, number>();
  const number = (members: string[]) => members.forEach((id, index) => row.set(id, index - (members.length - 1) / 2));
  columns.forEach(number);
  for (let sweep = 0; sweep < 4; sweep++) {
    for (const members of columns) {
      const centre = new Map(members.map((id) => {
        const near = neighbours.get(id)!;
        return [id, near.length ? near.reduce((sum, other) => sum + row.get(other)!, 0) / near.length : row.get(id)!];
      }));
      members.sort((a, b) => centre.get(a)! - centre.get(b)!);
      number(members);
    }
  }
  const top = Math.min(...row.values());
  return new Map(ids.map((id) => [id, { column: column.get(id)!, row: row.get(id)! - top }]));
}
