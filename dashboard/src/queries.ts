import { QueryClient, useInfiniteQuery, useQuery } from '@tanstack/react-query';
import {
  ApiError, getJson, type Analysis, type AnalysisSummary, type Compatibility, type Decision, type Dependency,
  type GithubConnection, type Project, type Revision, type Service,
} from './api';

const PAGE_SIZE = 25;
const PENDING_REFRESH_MS = 3000;

export const createQueryClient = () => new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 15_000,
      retry: (failures, error) => failures < 1 && error instanceof ApiError && error.canRetry,
      retryDelay: 400,
    },
  },
});

const useGet = <T,>(path: string) =>
  useQuery({ queryKey: [path], queryFn: ({ signal }) => getJson<T>(path, signal) });

export const useProjects = () => useGet<Project[]>('/projects');
export const useConnections = () => useGet<GithubConnection[]>('/github-connections');
export const useServices = () => useGet<Service[]>('/services');
export const useDependencies = () => useGet<Dependency[]>('/dependencies');
export const useRevisions = (serviceId: string) => useGet<Revision[]>(`/services/${serviceId}/contracts`);
export const useContract = (serviceId: string, number: number) =>
  useGet<{ content: string }>(`/services/${serviceId}/contracts/${number}`);
export const useCompatibility = (projectIds: string[]) =>
  useGet<Compatibility>(`/metrics/compatibility?${projectParams(projectIds)}`);

export const useAnalysis = (id: string) => useQuery({
  queryKey: ['analysis', id],
  queryFn: ({ signal }) => getJson<Analysis>(`/analyses/${encodeURIComponent(id)}`, signal),
  refetchInterval: (query) => (query.state.data?.status === 'PENDING' ? PENDING_REFRESH_MS : false),
});

export function useHistory(filter: { projectIds?: string[]; serviceId?: string; decision?: Decision }) {
  const params = projectParams(filter.projectIds ?? []);
  if (filter.serviceId) params.set('serviceId', filter.serviceId);
  if (filter.decision) params.set('decision', filter.decision);
  params.set('limit', String(PAGE_SIZE));
  return useInfiniteQuery({
    queryKey: ['history', params.toString()],
    queryFn: ({ pageParam, signal }) =>
      getJson<AnalysisSummary[]>(`/analyses?${params}${pageParam ? `&before=${pageParam}` : ''}`, signal),
    initialPageParam: '',
    getNextPageParam: (last) => (last.length === PAGE_SIZE ? last.at(-1)?.id : undefined),
  });
}

function projectParams(projectIds: string[]): URLSearchParams {
  return new URLSearchParams(projectIds.map((id) => ['projectId', id]));
}
