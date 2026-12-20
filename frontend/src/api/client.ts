import axios, { AxiosError } from 'axios';
import type { ProblemDetail } from './types';

/** Zentrale Axios-Instanz für alle Aufrufe unter /api. */
export const http = axios.create({
  baseURL: '/api',
  timeout: 60_000,
  headers: { Accept: 'application/json' },
});

/** Fehler mit deutscher Meldung aus dem Problem Detail des Backends. */
export class ApiError extends Error {
  constructor(
    message: string,
    readonly status: number | undefined,
    readonly problem: ProblemDetail | undefined,
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

export function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) {
    return error;
  }
  if (error instanceof AxiosError) {
    const problem = error.response?.data as ProblemDetail | undefined;
    const status = error.response?.status;
    let message = problem && typeof problem === 'object' ? problem.detail : undefined;
    if (!message) {
      message = status
        ? `Fehler ${status} vom Server.`
        : 'Der Server ist nicht erreichbar. Bitte die Verbindung prüfen.';
    }
    return new ApiError(
      message,
      status,
      problem && typeof problem === 'object' ? problem : undefined,
    );
  }
  return new ApiError(
    error instanceof Error ? error.message : 'Unbekannter Fehler',
    undefined,
    undefined,
  );
}

http.interceptors.response.use(
  (response) => response,
  (error: unknown) => Promise.reject(toApiError(error)),
);
