import { describe, expect, it } from 'vitest';
import type { Dependency } from '../src/api';
import { layout, toEdges } from '../src/graph';

const use = (consumerId: string, providerId: string, path = '/x'): Dependency =>
  ({ consumerId, providerId, method: 'GET', path, fields: [], testSuite: null });

describe('grafo', () => {
  it('une las operaciones entre los mismos servicios', () => {
    const edges = toEdges([use('a', 'b', '/x'), use('a', 'b', '/y'), use('b', 'a')]);
    expect(edges.map((edge) => edge.uses.length)).toEqual([2, 1]);
  });

  it('coloca a cada consumidor antes que todos sus proveedores', () => {
    const { positions } = layout(['a', 'b', 'c', 'd'], toEdges([use('a', 'd'), use('a', 'b'), use('b', 'c'), use('c', 'd')]));
    expect(['a', 'b', 'c', 'd'].map((id) => positions.get(id)!.column)).toEqual([0, 1, 2, 3]);
  });

  it('reserva un hueco propio para las flechas que saltan columnas', () => {
    const { positions, bends } = layout(['a', 'b', 'c'], toEdges([use('a', 'b'), use('b', 'c'), use('a', 'c')]));
    const [bend] = bends.get('a>c')!;
    expect(bend!.column).toBe(1);
    expect(bend!.row).not.toBe(positions.get('b')!.row);
    expect(bends.get('a>b')).toEqual([]);
  });

  it('no superpone servicios y admite ciclos', () => {
    const ids = ['a', 'b', 'c', 'd', 'e'];
    const { positions } = layout(ids, toEdges([use('a', 'b'), use('b', 'c'), use('c', 'a'), use('d', 'b'), use('e', 'b')]));
    expect(new Set([...positions.values()].map(({ column, row }) => `${column}/${row}`)).size).toBe(ids.length);
    expect(Math.min(...[...positions.values()].map(({ row }) => row))).toBe(0);
  });
});
