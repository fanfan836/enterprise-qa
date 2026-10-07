import { apiFetch, parseApiError } from './http'
import type { QaMessageDetail, QaMessageEvidences } from './qaHistory'

export type FeedbackCategory =
  | 'WRONG_ANSWER'
  | 'INCOMPLETE'
  | 'CITATION_MISMATCH'
  | 'OTHER'

export type FeedbackStatus = 'PENDING' | 'IN_PROGRESS' | 'RESOLVED' | 'CLOSED'

export interface FeedbackSummary {
  id: string
  username: string
  sessionId: string
  messageId: string
  category: FeedbackCategory
  description: string
  status: FeedbackStatus
  createdAt: string
  updatedAt: string
}

export interface FeedbackDetail extends FeedbackSummary {
  adminReply: string | null
  resolutionNote: string | null
  handledBy: string | null
  repliedAt: string | null
  resolvedAt: string | null
  linkedMessage: QaMessageDetail
  linkedEvidences: QaMessageEvidences
}

const categoryLabels: Record<FeedbackCategory, string> = {
  WRONG_ANSWER: '回答错误',
  INCOMPLETE: '内容不完整',
  CITATION_MISMATCH: '引用不符',
  OTHER: '其他',
}

const statusLabels: Record<FeedbackStatus, string> = {
  PENDING: '待处理',
  IN_PROGRESS: '处理中',
  RESOLVED: '已解决',
  CLOSED: '已关闭',
}

export function feedbackCategoryLabel(c: FeedbackCategory) {
  return categoryLabels[c]
}

export function feedbackStatusLabel(s: FeedbackStatus) {
  return statusLabels[s]
}

export async function createFeedback(payload: {
  sessionId: string
  messageId: string
  category: FeedbackCategory
  description: string
}): Promise<FeedbackSummary> {
  const response = await apiFetch('/api/qa/feedbacks', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  })
  if (!response.ok) await parseApiError(response)
  return (await response.json()) as FeedbackSummary
}

export async function listMyFeedbacks(): Promise<FeedbackSummary[]> {
  const response = await apiFetch('/api/qa/feedbacks')
  if (!response.ok) await parseApiError(response)
  return (await response.json()) as FeedbackSummary[]
}

export async function getMyFeedback(id: string): Promise<FeedbackDetail> {
  const response = await apiFetch(`/api/qa/feedbacks/${id}`)
  if (!response.ok) await parseApiError(response)
  return (await response.json()) as FeedbackDetail
}

export async function listAdminFeedbacks(): Promise<FeedbackSummary[]> {
  const response = await apiFetch('/api/qa/admin/feedbacks')
  if (!response.ok) await parseApiError(response)
  return (await response.json()) as FeedbackSummary[]
}

export async function getAdminFeedback(id: string): Promise<FeedbackDetail> {
  const response = await apiFetch(`/api/qa/admin/feedbacks/${id}`)
  if (!response.ok) await parseApiError(response)
  return (await response.json()) as FeedbackDetail
}

export async function updateAdminFeedback(
  id: string,
  payload: { status: FeedbackStatus; adminReply?: string; resolutionNote?: string },
): Promise<FeedbackDetail> {
  const response = await apiFetch(`/api/qa/admin/feedbacks/${id}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  })
  if (!response.ok) await parseApiError(response)
  return (await response.json()) as FeedbackDetail
}
