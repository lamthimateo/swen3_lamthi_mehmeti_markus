import type { DocumentDto, DocumentLabelDto, PageResponse, PickedFile } from "./types";

// Expo inlines EXPO_PUBLIC_* variables from .env.local when the app is bundled.
const BASE_URL = (process.env.EXPO_PUBLIC_API_URL ?? "http://localhost").replace(/\/$/, "");

export const PAGE_SIZE = 20;

/** An error the API answered with; the message is the "detail" of its Problem Details body. */
export class ApiError extends Error {
  constructor(message: string, readonly status: number) {
    super(message);
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response;
  try {
    response = await fetch(`${BASE_URL}${path}`, init);
  } catch {
    throw new ApiError(`Cannot reach the server at ${BASE_URL}. Is the phone on the same Wi-Fi?`, 0);
  }
  if (!response.ok) {
    throw new ApiError(await errorMessage(response), response.status);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

// errors are RFC 9457 Problem Details: {"title", "status", "detail", ...}
async function errorMessage(response: Response): Promise<string> {
  try {
    const body = await response.json();
    if (typeof body?.detail === "string") {
      return body.detail;
    }
  } catch {
    // not JSON, e.g. an nginx error page
  }
  return `Request failed (${response.status})`;
}

export function listDocuments(page: number): Promise<PageResponse<DocumentDto>> {
  return request(`/api/documents?page=${page}&size=${PAGE_SIZE}&sort=uploadDate,desc`);
}

export function searchDocuments(query: string): Promise<DocumentDto[]> {
  return request(`/api/documents/search?q=${encodeURIComponent(query)}`);
}

export function getDocument(id: number): Promise<DocumentDto> {
  return request(`/api/documents/${id}`);
}

export function getDocumentLabels(id: number): Promise<DocumentLabelDto[]> {
  return request(`/api/documents/${id}/labels`);
}

export function deleteDocument(id: number): Promise<void> {
  return request(`/api/documents/${id}`, { method: "DELETE" });
}

export function uploadDocument(file: PickedFile): Promise<DocumentDto> {
  const form = new FormData();
  // React Native's FormData takes a {uri, name, type} object for files instead of a Blob
  form.append("file", { uri: file.uri, name: file.name, type: file.mimeType } as unknown as Blob);
  return request("/api/documents", { method: "POST", body: form });
}
