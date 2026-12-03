// Shapes of the JSON the REST API returns (see the DTOs in swen3rest/.../dto).

export interface DocumentDto {
  id: number;
  filename: string;
  uploadDate: string;
  ocrText: string | null;
  summary: string | null; // null until the GenAI worker has summarized the document
  storagePath: string | null;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface LabelDto {
  id: number;
  name: string;
}

export interface DocumentLabelDto {
  id: number;
  documentId: number;
  label: LabelDto;
  weight: number;
}

/** A file picked on the phone, ready to upload. */
export interface PickedFile {
  uri: string;
  name: string;
  mimeType: string;
}
