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

function parseSseBlock(
  block: string,
  onDelta: (text: string) => void,
  onDone: (result: AskResult) => void,
) {
  let eventName = 'message'
  const dataLines: string[] = []
  for (const line of block.split('\n')) {
    if (line.startsWith('event:')) {
      eventName = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trim())
    }
  }
  const data = dataLines.join('\n')
  if (!data) {
    return
  }
  if (eventName === 'delta') {
    onDelta(data)
  } else if (eventName === 'done') {
    onDone(JSON.parse(data) as AskResult)
  }
}

/** 员工端：在用户可访问的全部已发布资料中检索并问答 */
export const QA_ALL_DOCUMENTS = '__ALL__'

export async function askKnowledgeBaseStream(
  question: string,
  topK: number,
  sessionId: string | null | undefined,
  onDelta: (text: string) => void,
): Promise<AskResult> {
  const response = await apiFetch('/api/qa/ask/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
    },
    body: JSON.stringify({ question, topK, sessionId: sessionId ?? null }),
  })
  if (!response.ok) {
    await parseApiError(response)
  }
  const reader = response.body?.getReader()
  if (!reader) {
    throw new Error('浏览器不支持流式响应')
  }

  let doneResult: AskResult | null = null
  const decoder = new TextDecoder()
  let buffer = ''
  while (true) {
    const { done, value } = await reader.read()
    if (done) {
      break
    }
    buffer += decoder.decode(value, { stream: true })
    let splitAt = buffer.indexOf('\n\n')
    while (splitAt >= 0) {
      const block = buffer.slice(0, splitAt)
      buffer = buffer.slice(splitAt + 2)
      parseSseBlock(block, onDelta, (result) => {
        doneResult = result
      })
      splitAt = buffer.indexOf('\n\n')
    }
  }
  if (buffer.trim()) {
    parseSseBlock(
      buffer,
      onDelta,
      (result) => {
        doneResult = result
      },
    )
  }
  if (!doneResult) {
    throw new Error('流式问答未完成')
  }
  return doneResult
}

export async function askDocumentStream(
  documentId: string,
  question: string,
  topK: number,
  sessionId: string | null | undefined,
  onDelta: (text: string) => void,
): Promise<AskResult> {
  const response = await apiFetch(`/api/documents/${documentId}/ask/stream`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
    },
    body: JSON.stringify({ question, topK, sessionId: sessionId ?? null }),
  })
  if (!response.ok) {
    await parseApiError(response)
  }
  const reader = response.body?.getReader()
  if (!reader) {
    throw new Error('浏览器不支持流式响应')
  }

  let doneResult: AskResult | null = null
  const decoder = new TextDecoder()
  let buffer = ''
  while (true) {
    const { done, value } = await reader.read()
    if (done) {
      break
    }
    buffer += decoder.decode(value, { stream: true })
    let splitAt = buffer.indexOf('\n\n')
    while (splitAt >= 0) {
      const block = buffer.slice(0, splitAt)
      buffer = buffer.slice(splitAt + 2)
      parseSseBlock(block, onDelta, (result) => {
        doneResult = result
      })
      splitAt = buffer.indexOf('\n\n')
    }
  }
  if (buffer.trim()) {
    parseSseBlock(
      buffer,
      onDelta,
      (result) => {
        doneResult = result
      },
    )
  }
  if (!doneResult) {
    throw new Error('流式问答未完成')
  }
  return doneResult
}
