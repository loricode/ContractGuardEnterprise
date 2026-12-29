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

export const edgeKey = (edge: { consumerId: string; providerId: string }) => `${edge.consumerId}>${edge.providerId}`;

/** Une en una sola flecha todas las operaciones entre dos servicios. */
export function toEdges(dependencies: Dependency[]): Edge[] {
  const edges = new Map<string, Edge>();
  for (const use of dependencies) {
    const key = edgeKey(use);
    const edge = edges.get(key);
    if (edge) edge.uses.push(use);
    else edges.set(key, { consumerId: use.consumerId, providerId: use.providerId, uses: [use] });
  }
  return [...edges.values()];
}

/**
 * Coloca cada consumidor a la izquierda de sus proveedores y ordena las columnas para reducir cruces.
 * `bends` contiene los huecos reservados para que una flecha larga no pase por detrás de otros servicios.
 */
export function layout(ids: string[], edges: Edge[]): { positions: Map<string, Position>; bends: Map<string, Position[]> } {
  const providers = new Map(ids.map((id) => [id, [] as string[]]));
  for (const { consumerId, providerId } of edges) {
    providers.get(consumerId)!.push(providerId);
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
  const neighbours = new Map<string, string[]>();
  const place = (id: string, at: number) => {
    (columns[at] ??= []).push(id);
    neighbours.set(id, []);
  };
  for (const id of ids) place(id, column.get(id)!);
  const slots = new Map<string, string[]>();
  for (const edge of edges) {
    const { consumerId, providerId } = edge;
    const reserved: string[] = [];
    for (let at = column.get(consumerId)! + 1; at < column.get(providerId)!; at++) {
      reserved.push(`${edgeKey(edge)}#${at}`);
      place(reserved.at(-1)!, at);
      column.set(reserved.at(-1)!, at);
    }
    slots.set(edgeKey(edge), reserved);
    const chain = [consumerId, ...reserved, providerId];
    chain.slice(1).forEach((id, index) => {
      neighbours.get(id)!.push(chain[index]!);
      neighbours.get(chain[index]!)!.push(id);
    });
  }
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
  const position = (id: string): Position => ({ column: column.get(id)!, row: row.get(id)! - top });
  return {
    positions: new Map(ids.map((id) => [id, position(id)])),
    bends: new Map([...slots].map(([key, reserved]) => [key, reserved.map(position)])),
  };
}
