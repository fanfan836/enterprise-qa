import { apiFetch, parseApiError } from './http'

export interface AskEvidence {
  citation: number
  chunkId: string
  chunkIndex: number
  pageNumber: number
  originalFilename: string
  title: string
  text: string
  distance: number
}

export interface AskResult {
  documentId: string
  question: string
  answer: string
  grounded: boolean
  status: string
  chatModel: string
  embeddingModel: string
  indexStartPage: number | null
  indexEndPage: number | null
  candidateCount: number
  citedCount: number
  retrievalMs: number
  generationMs: number
  totalMs: number
  candidates: AskEvidence[]
  evidences: AskEvidence[]
  contextTurnCount: number
  sessionId: string | null
  messageId: string | null
}

export async function askDocument(
  documentId: string,
  question: string,
  topK = 5,
  sessionId?: string | null,
): Promise<AskResult> {
  const response = await apiFetch(`/api/documents/${documentId}/ask`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ question, topK, sessionId: sessionId ?? null }),
  })
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as AskResult
}
