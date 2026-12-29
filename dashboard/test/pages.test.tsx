import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { delay, http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { BILLING, BLOCKED, CUSTOMER, FACTURACION, INVALID, LOGISTICA, PENDING, VENTAS, analyses, history, noData } from './fixtures';
import { open, requests, respond, server } from './server';

const address = () => screen.getByTestId('address').textContent;
const rows = (table: HTMLElement) => within(table).getAllByRole('row').slice(1);

describe('resumen', () => {
  it('muestra el porcentaje, las decisiones y los servicios con más riesgo', async () => {
    open('/');
    expect(screen.getByRole('status')).toHaveTextContent('Cargando');
    const summary = await screen.findByRole('region', { name: /últimos 30 días/ });
    expect(summary).toHaveTextContent('70 %');
    expect(summary).toHaveTextContent('Bloqueados3');
    expect(screen.getByRole('link', { name: 'customer-api' })).toHaveAttribute('href', `/analyses/${BLOCKED}`);
    expect(screen.getByRole('img', { name: /14 dic.*Sin análisis/ })).toBeInTheDocument();
  });

  it('no inventa un porcentaje sin análisis', async () => {
    respond('/metrics/compatibility', 200, noData);
    open('/');
    expect(await screen.findByText(/No hay datos de los últimos 30 días/)).toBeInTheDocument();
    expect(screen.queryByText(/%/)).not.toBeInTheDocument();
  });

  it('muestra las relaciones y la conexión del proyecto elegido', async () => {
    const user = open('/');
    await user.selectOptions(await screen.findByLabelText('Proyecto'), 'Ventas');
    const panel = await screen.findByRole('region', { name: 'Proyecto Ventas' });
    expect(panel).toHaveTextContent('Facturación');
    await waitFor(() => expect(panel).toHaveTextContent('GitHub comercial'));
    expect(requests).toContain(`GET /api/v1/metrics/compatibility?projectId=${VENTAS}`);
  });

  it('explica el fallo y permite reintentar', async () => {
    server.use(http.get('*/api/v1/projects', () => new HttpResponse('<html>', { status: 502 })));
    const user = open('/');
    expect(await screen.findByRole('alert')).toHaveTextContent('no está disponible');
    server.resetHandlers();
    await user.click(screen.getByRole('button', { name: 'Reintentar' }));
    expect(await screen.findByText('70 %', { selector: 'strong' })).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});

describe('proyecto y relacionados', () => {
  it('filtra catálogo, historial y métricas, y conserva la elección al navegar', async () => {
    const user = open(`/services?project=${VENTAS}`);
    const table = await screen.findByRole('table', { name: 'Servicios' });
    expect(rows(table)).toHaveLength(2);

    await user.click(screen.getByLabelText('Incluir proyectos relacionados'));
    expect(rows(screen.getByRole('table', { name: 'Servicios' }))).toHaveLength(4);
    expect(screen.queryByText('shipping-api')).not.toBeInTheDocument();

    await user.click(screen.getByRole('link', { name: 'Análisis' }));
    await screen.findByRole('table', { name: /Análisis/ });
    expect(address()).toBe(`/analyses?project=${VENTAS}&related=1`);
    expect(requests.at(-1)).toContain(`projectId=${VENTAS}&projectId=${FACTURACION}`);
    expect(screen.getByRole('heading', { level: 1 })).toHaveFocus();
  });

  it('incluye los relacionados en el grafo y en el resumen', async () => {
    const user = open(`/graph?project=${VENTAS}`);
    await screen.findByText(/con servicios de otros proyectos no se muestra/);
    await user.click(screen.getByLabelText('Incluir proyectos relacionados'));
    expect(await screen.findByRole('button', { name: /billing-service/ })).toBeInTheDocument();
    expect(screen.queryByText(/con servicios de otros proyectos/)).not.toBeInTheDocument();

    await user.click(screen.getByRole('link', { name: 'Compatibilidad' }));
    await screen.findByRole('region', { name: /últimos 30 días/ });
    expect(requests).toContain(`GET /api/v1/metrics/compatibility?projectId=${VENTAS}&projectId=${FACTURACION}`);
  });
});

describe('servicios', () => {
  it('busca sin distinguir tildes ni mayúsculas', async () => {
    const user = open('/services');
    await user.type(await screen.findByRole('searchbox'), 'FACTURACION cobros');
    expect(screen.getByText('1 servicio')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'billing-service' })).toBeInTheDocument();
    await user.type(screen.getByRole('searchbox'), 'zzz');
    expect(screen.getByText(/Ningún servicio coincide/)).toBeInTheDocument();
  });

  it('muestra propietario, consumidores, revisiones y contrato', async () => {
    const user = open(`/services/${CUSTOMER}`);
    expect(await screen.findByRole('heading', { level: 1, name: 'customer-api' })).toBeInTheDocument();
    expect(rows(await screen.findByRole('table', { name: 'Consumidores' }))).toHaveLength(2);
    expect(screen.getByText('No declara usar otros servicios.')).toBeInTheDocument();
    await user.click(await screen.findByRole('button', { name: /revisión 2/ }));
    expect(await screen.findByRole('region', { name: 'Contrato de la revisión 2' })).toHaveTextContent('openapi: 3.0.3');
  });

  it('indica que un servicio no existe', async () => {
    open('/services/otro');
    expect(await screen.findByRole('heading', { name: 'Servicio no encontrado' })).toBeInTheDocument();
  });
});

describe('dependencias', () => {
  it('destaca consumidores y proveedores del servicio elegido', async () => {
    const user = open('/graph');
    await user.click(await screen.findByRole('button', { name: /billing-service/ }));
    expect(screen.getByRole('button', { name: /billing-service/ })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByRole('button', { name: /customer-api/ })).toHaveTextContent('Proveedor');
    expect(screen.getByRole('button', { name: /web-portal/ })).toHaveTextContent('Consumidor');
    const detail = screen.getByRole('complementary', { name: 'Detalle de billing-service' });
    expect(detail).toHaveTextContent('Lo usanweb-portal');
    expect(detail).toHaveTextContent('Usacustomer-api');
    expect(address()).toBe(`/graph?service=${BILLING}`);
  });

  it('ofrece la misma información como lista', async () => {
    open('/graph');
    const list = rows(await screen.findByRole('table', { name: 'Lista de dependencias' }));
    expect(list).toHaveLength(2);
    expect(list[0]).toHaveTextContent('billing-servicecustomer-apiGET /customers/{id}GET /customers');
  });

  it('avisa de las dependencias que quedan fuera del proyecto', async () => {
    open(`/graph?project=${VENTAS}`);
    expect(await screen.findByText(/1 dependencia con servicios de otros proyectos no se muestra/)).toBeInTheDocument();
    expect(screen.getByText('No hay dependencias entre estos servicios.')).toBeInTheDocument();
  });

  it('muestra un proyecto sin dependencias', async () => {
    open(`/graph?project=${LOGISTICA}`);
    expect(await screen.findByRole('button', { name: /shipping-api/ })).toBeInTheDocument();
    expect(screen.queryByText(/otros proyectos/)).not.toBeInTheDocument();
  });
});

describe('análisis', () => {
  it('filtra por decisión', async () => {
    const user = open('/analyses');
    expect(rows(await screen.findByRole('table'))).toHaveLength(3);
    await user.selectOptions(screen.getByLabelText('Decisión'), 'Bloqueado');
    await waitFor(() => expect(rows(screen.getByRole('table'))).toHaveLength(1));
  });

  it('carga los anteriores a partir del último mostrado', async () => {
    const page = (from: number, size: number) => Array.from({ length: size }, (_, index) => (
      { ...history[0]!, id: `id-${from + index}`, pullRequest: from + index }));
    server.use(http.get('*/api/v1/analyses', ({ request }) =>
      HttpResponse.json(new URL(request.url).searchParams.get('before') === 'id-25' ? page(26, 3) : page(1, 25))));
    const user = open('/analyses');
    await user.click(await screen.findByRole('button', { name: 'Mostrar anteriores' }));
    await waitFor(() => expect(rows(screen.getByRole('table'))).toHaveLength(28));
    expect(screen.queryByRole('button', { name: 'Mostrar anteriores' })).not.toBeInTheDocument();
  });

  it('explica qué causó el bloqueo y filtra los cambios', async () => {
    const user = open(`/analyses/${BLOCKED}`);
    expect(await screen.findByRole('region', { name: 'Motivos de la decisión' })).toHaveTextContent('billing-service (Facturación)');
    expect(screen.getByRole('region', { name: /Riesgo: 77\/100, crítico/ })).toHaveTextContent('Severidad máxima: incompatible');
    const affected = rows(screen.getByRole('table', { name: 'Servicios afectados' }));
    expect(affected[0]).toHaveTextContent('response.customerId');
    expect(affected[1]).toHaveTextContent('customer-api → billing-service → web-portal');
    expect(screen.getByRole('table', { name: 'Pruebas recomendadas' })).toHaveTextContent('billing-contract-tests');

    const changes = () => rows(screen.getByRole('table', { name: 'Cambios del contrato' }));
    expect(changes()).toHaveLength(3);
    expect(changes()[0]).toHaveTextContent('Incompatible');
    await user.click(screen.getByRole('button', { name: 'Compatible (1)' }));
    expect(changes()).toHaveLength(1);
  });

  it('muestra los errores de un contrato no válido', async () => {
    open(`/analyses/${INVALID}`);
    expect(await screen.findByText('Falta info.title')).toBeInTheDocument();
    expect(screen.queryByText(/Motivos/)).not.toBeInTheDocument();
  });

  it('se actualiza sola mientras está en curso', async () => {
    let calls = 0;
    server.use(http.get(`*/api/v1/analyses/${PENDING}`, () =>
      HttpResponse.json({ ...analyses[calls++ ? 0 : 2]!, id: PENDING })));
    open(`/analyses/${PENDING}`);
    expect(await screen.findByText(/está en curso/)).toBeInTheDocument();
    expect(await screen.findByText('Bloqueado', {}, { timeout: 4500 })).toBeInTheDocument();
  });

  it('indica que un análisis no existe', async () => {
    open('/analyses/otro');
    expect(await screen.findByRole('alert')).toHaveTextContent('No existe el análisis');
  });
});

describe('laboratorio', () => {
  const write = (name: string, value: string) => fireEvent.change(screen.getByLabelText(name), { target: { value } });

  it('compara un archivo con un texto escrito', async () => {
    const user = open('/lab');
    expect(screen.getByRole('button', { name: 'Comparar' })).toBeDisabled();
    await user.upload(screen.getByLabelText(/Cargar contrato actual/), new File(['openapi: 3.0.3'], 'a.yaml'));
    await waitFor(() => expect(screen.getByLabelText('Contrato actual')).toHaveValue('openapi: 3.0.3'));
    write('Contrato propuesto', 'openapi: 3.0.3 # nuevo');
    await user.click(screen.getByRole('button', { name: 'Comparar' }));
    expect(await screen.findByRole('table', { name: 'Cambios del contrato' })).toBeInTheDocument();
    expect(screen.getByText('Posibles cambios de nombre.')).toBeInTheDocument();

    write('Contrato propuesto', 'openapi: otro');
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
  });

  it('muestra los errores de cada contrato y conserva el texto', async () => {
    const user = open('/lab');
    write('Contrato actual', 'openapi: 3.0.3');
    write('Contrato propuesto', 'esto no es un contrato');
    await user.click(screen.getByRole('button', { name: 'Comparar' }));
    await waitFor(() => expect(screen.getByLabelText('Contrato propuesto')).toHaveAccessibleDescription('Falta la versión de OpenAPI'));
    expect(screen.getByLabelText('Contrato propuesto')).toHaveValue('esto no es un contrato');
    expect(screen.getByLabelText('Contrato actual')).toHaveValue('openapi: 3.0.3');
    expect(screen.getByLabelText('Contrato actual')).toBeValid();
  });

  it('descarta la respuesta de un texto que ya cambió', async () => {
    server.use(http.post('*/api/v1/contracts/comparisons', async () => {
      await delay(100);
      return HttpResponse.json({ severity: 'COMPATIBLE', changes: [], possibleRenames: [] });
    }));
    const user = open('/lab');
    write('Contrato actual', 'openapi: a');
    write('Contrato propuesto', 'openapi: b');
    await user.click(screen.getByRole('button', { name: 'Comparar' }));
    write('Contrato propuesto', 'openapi: c');
    await new Promise((done) => setTimeout(done, 200));
    expect(screen.queryByText('Resultado')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Comparar' })).toBeEnabled();
  });

  it('rechaza archivos de más de 1 MB sin perder el texto', async () => {
    const user = open('/lab');
    write('Contrato actual', 'anterior');
    await user.upload(screen.getByLabelText(/Cargar contrato actual/), new File(['x'.repeat(1024 * 1024 + 1)], 'grande.json'));
    expect(await screen.findByText(/supera el máximo/)).toBeInTheDocument();
    expect(screen.getByLabelText('Contrato actual')).toHaveValue('anterior');
  });
});
