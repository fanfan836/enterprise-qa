import { apiFetch, parseApiError } from './http'

export type KnowledgeBaseStatus = 'ENABLED' | 'DISABLED'

export interface KnowledgeBaseSummary {
  id: string
  name: string
  description: string
  status: KnowledgeBaseStatus
  createdAt: string
  updatedAt: string
  grantCount: number
}

export interface KnowledgeBaseInput {
  name: string
  description?: string
  status: KnowledgeBaseStatus
}

export async function listKnowledgeBases(): Promise<KnowledgeBaseSummary[]> {
  const response = await apiFetch('/api/knowledge-bases')
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as KnowledgeBaseSummary[]
}

export async function listAccessibleKnowledgeBases(): Promise<KnowledgeBaseSummary[]> {
  const response = await apiFetch('/api/knowledge-bases/accessible')
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as KnowledgeBaseSummary[]
}

export async function createKnowledgeBase(input: KnowledgeBaseInput): Promise<KnowledgeBaseSummary> {
  const response = await apiFetch('/api/knowledge-bases', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(input),
  })
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as KnowledgeBaseSummary
}

export async function updateKnowledgeBase(
  id: string,
  input: KnowledgeBaseInput,
): Promise<KnowledgeBaseSummary> {
  const response = await apiFetch(`/api/knowledge-bases/${id}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(input),
  })
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as KnowledgeBaseSummary
}

export async function listKnowledgeBaseGrants(id: string): Promise<string[]> {
  const response = await apiFetch(`/api/knowledge-bases/${id}/grants`)
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as string[]
}

export async function updateKnowledgeBaseGrants(id: string, usernames: string[]): Promise<string[]> {
  const response = await apiFetch(`/api/knowledge-bases/${id}/grants`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ usernames }),
  })
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as string[]
}

export function knowledgeBaseStatusLabel(status: KnowledgeBaseStatus): string {
  return status === 'ENABLED' ? '启用' : '停用'
}
