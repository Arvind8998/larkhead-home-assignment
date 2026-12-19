import axios, { AxiosError } from 'axios';
import type {
  ClientEngagement,
  CoachSummary,
  DayOverview,
  IngestStatus,
  MemberDetail,
  MorningList,
  OutreachRun,
} from './types';

export const DEFAULT_DATE = '2026-11-30';

const baseURL = process.env.NEXT_PUBLIC_API_BASE_URL ?? 'http://localhost:8081';

export const api = axios.create({
  baseURL,
  timeout: 30_000,
  headers: { 'Content-Type': 'application/json' },
});

/** A full outreach run walks the whole caseload, so it gets a longer leash than a page load. */
const RUN_TIMEOUT_MS = 300_000;

/**
 * The API's error body carries a message worth showing. Without this, a coach whose policy
 * service is down sees "Request failed with status code 503" and has to ask an engineer.
 */
export function describeError(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const axiosError = error as AxiosError<{ message?: string }>;
    if (axiosError.response?.data?.message) {
      return axiosError.response.data.message;
    }
    if (axiosError.code === 'ECONNREFUSED' || axiosError.message.includes('Network Error')) {
      return `Cannot reach the API at ${baseURL}. Is the Spring Boot app running on port 8081?`;
    }
    return axiosError.message;
  }
  return error instanceof Error ? error.message : 'Something went wrong';
}

export async function fetchCoaches(date = DEFAULT_DATE): Promise<CoachSummary[]> {
  const { data } = await api.get<CoachSummary[]>('/api/coaches', { params: { date } });
  return data;
}

export async function fetchMorningList(coachId: string, date = DEFAULT_DATE): Promise<MorningList> {
  const { data } = await api.get<MorningList>(`/api/coaches/${coachId}/morning-list`, {
    params: { date },
  });
  return data;
}

export async function fetchOverview(date = DEFAULT_DATE): Promise<DayOverview> {
  const { data } = await api.get<DayOverview>('/api/overview', { params: { date } });
  return data;
}

export async function fetchMember(memberId: string, date = DEFAULT_DATE): Promise<MemberDetail> {
  const { data } = await api.get<MemberDetail>(`/api/members/${memberId}`, { params: { date } });
  return data;
}

export async function runOutreach(date = DEFAULT_DATE, dryRun = true): Promise<OutreachRun> {
  const { data } = await api.post<OutreachRun>('/api/outreach/runs', null, {
    params: { date, dryRun },
    timeout: RUN_TIMEOUT_MS,
  });
  return data;
}

export async function fetchOutreachRuns(): Promise<OutreachRun[]> {
  const { data } = await api.get<OutreachRun[]>('/api/outreach/runs');
  return data;
}

export async function fetchClientEngagement(date = DEFAULT_DATE): Promise<ClientEngagement[]> {
  const { data } = await api.get<ClientEngagement[]>('/api/metrics/clients', { params: { date } });
  return data;
}

export async function fetchStatus(): Promise<IngestStatus> {
  const { data } = await api.get<IngestStatus>('/api/metrics/status');
  return data;
}
