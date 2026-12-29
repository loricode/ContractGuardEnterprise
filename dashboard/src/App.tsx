import { NavLink, Route, Routes } from 'react-router';
import { Empty, PageTitle, ScopedLink } from './components';
import { AnalysisPage } from './pages/AnalysisPage';
import { GraphPage } from './pages/GraphPage';
import { HistoryPage } from './pages/HistoryPage';
import { LabPage } from './pages/LabPage';
import { ServicePage } from './pages/ServicePage';
import { ServicesPage } from './pages/ServicesPage';
import { SummaryPage } from './pages/SummaryPage';
import { useScopeSearch } from './scope';

const sections = [
  ['/', 'Compatibilidad'],
  ['/services', 'Servicios'],
  ['/graph', 'Dependencias'],
  ['/analyses', 'Análisis'],
  ['/lab', 'Laboratorio'],
] as const;

export function App() {
  const search = useScopeSearch();
  return (
    <>
      <a className="skip" href="#content">Ir al contenido</a>
      <header>
        <p className="brand">ContractGuard</p>
        <nav aria-label="Principal">
          {sections.map(([pathname, label]) => (
            <NavLink key={pathname} to={{ pathname, search }} end={pathname === '/'}>{label}</NavLink>
          ))}
        </nav>
      </header>
      <main id="content" tabIndex={-1}>
        <Routes>
          <Route index element={<SummaryPage />} />
          <Route path="services" element={<ServicesPage />} />
          <Route path="services/:id" element={<ServicePage />} />
          <Route path="graph" element={<GraphPage />} />
          <Route path="analyses" element={<HistoryPage />} />
          <Route path="analyses/:id" element={<AnalysisPage />} />
          <Route path="lab" element={<LabPage />} />
          <Route
            path="*"
            element={(
              <>
                <PageTitle text="Página no encontrada" />
                <Empty>Esta dirección no existe. <ScopedLink to="/">Ir al inicio</ScopedLink></Empty>
              </>
            )}
          />
        </Routes>
      </main>
    </>
  );
}
