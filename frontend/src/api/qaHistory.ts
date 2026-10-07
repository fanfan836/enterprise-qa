import { apiFetch, parseApiError } from './http'

export interface QaSessionSummary {
  id: string
  title: string
  documentId: string
  originalFilename: string
  messageCount: number
  createdAt: string
  updatedAt: string
}

export interface QaMessageSummary {
  id: string
  question: string
  answerPreview: string
  grounded: boolean
  status: string
  createdAt: string
  accessRestricted: boolean
  restrictionReason: string | null
}

export interface QaSessionDetail {
  id: string
  title: string
  documentId: string
  originalFilename: string
  createdAt: string
  updatedAt: string
  messages: QaMessageSummary[]
}

export interface QaMessageDetail {
  id: string
  sessionId: string
  documentId: string
  originalFilename: string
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
  createdAt: string
  accessRestricted: boolean
  restrictionReason: string | null
}

export interface QaMessageEvidences {
  messageId: string
  documentId: string
  accessRestricted: boolean
  restrictionReason: string | null
  candidates: import('./qa').AskEvidence[]
  evidences: import('./qa').AskEvidence[]
}

export async function listQaSessions(): Promise<QaSessionSummary[]> {
  const response = await apiFetch('/api/qa/sessions')
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as QaSessionSummary[]
}

export async function getQaSession(sessionId: string): Promise<QaSessionDetail> {
  const response = await apiFetch(`/api/qa/sessions/${sessionId}`)
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as QaSessionDetail
}

export async function getQaMessage(sessionId: string, messageId: string): Promise<QaMessageDetail> {
  const response = await apiFetch(`/api/qa/sessions/${sessionId}/messages/${messageId}`)
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as QaMessageDetail
}

export async function getQaMessageEvidences(
  sessionId: string,
  messageId: string,
): Promise<QaMessageEvidences> {
  const response = await apiFetch(
    `/api/qa/sessions/${sessionId}/messages/${messageId}/evidences`,
  )
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as QaMessageEvidences
}
