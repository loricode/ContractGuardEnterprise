import { QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter, useLocation } from 'react-router';
import { App } from '../src/App';
import { createQueryClient } from '../src/queries';
import { answer } from './fixtures';

/** Peticiones recibidas, para comprobar los filtros enviados. */
export const requests: string[] = [];

export const server = setupServer(
  http.all('*/api/v1/*', async ({ request }) => {
    const url = new URL(request.url);
    requests.push(`${request.method} ${url.pathname}${url.search}`);
    const body = request.method === 'POST' ? await request.json() as { base: string; head: string } : undefined;
    const reply = answer(request.method, url, body);
    return HttpResponse.json(reply.body as object, { status: reply.status });
  }),
);

/** Sustituye la respuesta de una ruta durante la prueba. */
export function respond(path: string, status: number, body: object) {
  server.use(http.all(`*/api/v1${path}`, () => HttpResponse.json(body, { status })));
}

const Address = () => {
  const { pathname, search } = useLocation();
  return <span data-testid="address">{pathname + search}</span>;
};

export function open(address: string) {
  requests.length = 0;
  render(
    <QueryClientProvider client={createQueryClient()}>
      <MemoryRouter initialEntries={[address]}>
        <App />
        <Address />
      </MemoryRouter>
    </QueryClientProvider>,
  );
  return userEvent.setup();
}
