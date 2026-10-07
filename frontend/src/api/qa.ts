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
}

interface ApiErrorBody {
  status: number
  error: string
  message: string
}

async function parseError(response: Response): Promise<never> {
  let message = `请求失败（HTTP ${response.status}）`
  try {
    const body = (await response.json()) as ApiErrorBody
    if (body.message) {
      message = body.message
    }
  } catch {
    // ignore
  }
  throw new Error(message)
}

export async function askDocument(
  documentId: string,
  question: string,
  topK = 5,
): Promise<AskResult> {
  const response = await fetch(`/api/documents/${documentId}/ask`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ question, topK }),
  })
  if (!response.ok) {
    await parseError(response)
  }
  return (await response.json()) as AskResult
}
