import { apiFetch, parseApiError } from './http'

export type DocumentParseStatus =
  | 'PARSED'
  | 'ENCRYPTED'
  | 'INVALID_FORMAT'
  | 'NO_TEXT'
  | 'PARSE_FAILED'

export type DocumentIndexStatus = 'NOT_INDEXED' | 'INDEXING' | 'INDEXED' | 'INDEX_FAILED'

export type DocumentPublishStatus = 'DRAFT' | 'PUBLISHED' | 'UNPUBLISHED'

export interface DocumentPage {
  pageNumber: number
  text: string
  hasText: boolean
}

export interface DocumentSummary {
  id: string
  knowledgeBaseId: string | null
  originalFilename: string
  fileHash: string
  fileSizeBytes: number
  parseStatus: DocumentParseStatus
  parseMessage: string
  totalPages: number
  indexStartPage: number | null
  indexEndPage: number | null
  indexStatus: DocumentIndexStatus
  publishStatus: DocumentPublishStatus
  chunkCount: number
  uploadedAt: string
  publishedAt: string | null
}

export interface DocumentDetail extends DocumentSummary {
  storageFilename: string
  pages: DocumentPage[]
  indexMessage: string | null
  indexVersionKey: string | null
  embeddingModel: string | null
  embeddingDimensions: number | null
  indexedAt: string | null
  parsedAt: string
}

export interface DocumentIndexResult {
  documentId: string
  indexStatus: DocumentIndexStatus
  indexMessage: string
  indexVersionKey: string | null
  chunkCount: number
  embeddingModel: string | null
  embeddingDimensions: number | null
  indexedAt: string | null
  skipped: boolean
}

export interface ChunkSummary {
  id: string
  chunkIndex: number
  pageNumber: number
  title: string
  text: string
  contentHash: string
  hasEmbedding: boolean
  embeddingDimensions: number
}

export interface VectorSearchHit {
  chunkId: string
  documentId: string
  originalFilename: string
  chunkIndex: number
  pageNumber: number
  title: string
  text: string
  distance: number
}

export interface VectorSearchResult {
  query: string
  embeddingModel: string
  embeddingDimensions: number
  hits: VectorSearchHit[]
}

const MAX_FILE_SIZE_BYTES = 20 * 1024 * 1024

export function validatePdfFile(file: File): string | null {
  if (!file.name.toLowerCase().endsWith('.pdf')) {
    return '仅支持 .pdf 文件'
  }
  if (file.size > MAX_FILE_SIZE_BYTES) {
    return '文件大小不能超过 20MB'
  }
  return null
}

export async function uploadDocument(file: File, knowledgeBaseId?: string): Promise<DocumentDetail> {
  const validationError = validatePdfFile(file)
  if (validationError) {
    throw new Error(validationError)
  }

  const formData = new FormData()
  formData.append('file', file)
  const query = knowledgeBaseId ? `?knowledgeBaseId=${encodeURIComponent(knowledgeBaseId)}` : ''

  const response = await apiFetch(`/api/documents/upload${query}`, {
    method: 'POST',
    body: formData,
  })

  if (!response.ok) {
    await parseApiError(response)
  }

  return (await response.json()) as DocumentDetail
}

export async function listDocuments(): Promise<DocumentSummary[]> {
  const response = await apiFetch('/api/documents')
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as DocumentSummary[]
}

export async function getDocument(id: string): Promise<DocumentDetail> {
  const response = await apiFetch(`/api/documents/${id}`)
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as DocumentDetail
}

export async function updateIndexRange(
  id: string,
  startPage: number,
  endPage: number,
): Promise<DocumentDetail> {
  const response = await apiFetch(`/api/documents/${id}/index-range`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ startPage, endPage }),
  })
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as DocumentDetail
}

export async function publishDocument(id: string): Promise<DocumentDetail> {
  const response = await apiFetch(`/api/documents/${id}/publish`, { method: 'POST' })
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as DocumentDetail
}

export async function unpublishDocument(id: string): Promise<DocumentDetail> {
  const response = await apiFetch(`/api/documents/${id}/unpublish`, { method: 'POST' })
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as DocumentDetail
}

export async function indexDocument(id: string): Promise<DocumentIndexResult> {
  const response = await apiFetch(`/api/documents/${id}/index`, { method: 'POST' })
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as DocumentIndexResult
}

export async function listChunks(id: string): Promise<ChunkSummary[]> {
  const response = await apiFetch(`/api/documents/${id}/chunks`)
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as ChunkSummary[]
}

export async function searchDocuments(query: string, topK = 5): Promise<VectorSearchResult> {
  const response = await apiFetch('/api/documents/search', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ query, topK }),
  })
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as VectorSearchResult
}

export function formatFileSize(bytes: number): string {
  if (bytes < 1024) {
    return `${bytes} B`
  }
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`
  }
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

export function parseStatusLabel(status: DocumentParseStatus): string {
  switch (status) {
    case 'PARSED':
      return '解析成功'
    case 'ENCRYPTED':
      return '已加密'
    case 'INVALID_FORMAT':
      return '格式无效'
    case 'NO_TEXT':
      return '无可提取文字'
    case 'PARSE_FAILED':
      return '解析失败'
    default:
      return status
  }
}

export interface VectorSearchHit {
  chunkId: string
  documentId: string
  originalFilename: string
  chunkIndex: number
  pageNumber: number
  title: string
  text: string
  distance: number
}

export interface VectorSearchResult {
  query: string
  embeddingModel: string
  embeddingDimensions: number
  hits: VectorSearchHit[]
}

export async function searchVectors(query: string, topK = 5): Promise<VectorSearchResult> {
  const response = await apiFetch('/api/documents/search', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ query, topK }),
  })
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as VectorSearchResult
}

export function indexStatusLabel(status: DocumentIndexStatus): string {
  switch (status) {
    case 'NOT_INDEXED':
      return '未索引'
    case 'INDEXING':
      return '处理中'
    case 'INDEXED':
      return '成功'
    case 'INDEX_FAILED':
      return '失败'
    default:
      return status
  }
}

export function publishStatusLabel(status: DocumentPublishStatus): string {
  switch (status) {
    case 'PUBLISHED':
      return '已发布'
    case 'UNPUBLISHED':
      return '已下架'
    default:
      return '草稿'
  }
}

export function publishStatusType(
  status: DocumentPublishStatus,
): 'success' | 'warning' | 'danger' | 'info' {
  switch (status) {
    case 'PUBLISHED':
      return 'success'
    case 'UNPUBLISHED':
      return 'danger'
    default:
      return 'warning'
  }
}

export function indexStatusType(
  status: DocumentIndexStatus,
): 'success' | 'warning' | 'danger' | 'info' {
  switch (status) {
    case 'INDEXED':
      return 'success'
    case 'INDEXING':
      return 'info'
    case 'INDEX_FAILED':
      return 'danger'
    default:
      return 'warning'
  }
}

export function parseStatusType(
  status: DocumentParseStatus,
): 'success' | 'warning' | 'danger' | 'info' {
  switch (status) {
    case 'PARSED':
      return 'success'
    case 'NO_TEXT':
      return 'warning'
    case 'ENCRYPTED':
    case 'INVALID_FORMAT':
    case 'PARSE_FAILED':
      return 'danger'
    default:
      return 'info'
  }
}
