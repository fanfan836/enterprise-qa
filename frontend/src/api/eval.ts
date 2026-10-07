import { apiFetch, parseApiError } from './http'

export type RetrievalMode = 'vector' | 'bm25' | 'hybrid'

export interface EvalCaseSummary {
  id: string
  category: string
  question: string
}

export interface EvalTestSetInfo {
  version: string
  documentId: string
  caseCount: number
  cases: EvalCaseSummary[]
}

export interface EvalCaseResult {
  caseId: string
  category: string
  question: string
  groundedMatch: boolean
  refusalMatch: boolean
  keywordPass: boolean
  missedKeywords: string[]
  candidateCount: number
  citedCount: number
  retrievalMs: number
  generationMs: number
  totalMs: number
  status: string
  answerPreview: string
}

export interface EvalBatchResult {
  testSetVersion: string
  documentId: string
  retrievalMode: RetrievalMode
  totalCases: number
  groundedMatchCount: number
  refusalMatchCount: number
  keywordPassCount: number
  avgRetrievalMs: number
  avgGenerationMs: number
  avgTotalMs: number
  results: EvalCaseResult[]
}

export async function getSealedTestSet(): Promise<EvalTestSetInfo> {
  const response = await apiFetch('/api/eval/sealed-test-set')
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as EvalTestSetInfo
}

export async function runSealedEval(
  retrievalMode: RetrievalMode,
  topK = 5,
): Promise<EvalBatchResult> {
  const response = await apiFetch('/api/eval/run', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ retrievalMode, topK }),
  })
  if (!response.ok) {
    await parseApiError(response)
  }
  return (await response.json()) as EvalBatchResult
}
