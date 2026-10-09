import { apiFetch, parseApiError } from './http'

export interface AskEvidence {
  documentId?: string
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
      dataLines.push(line.slice(5).replace(/^ /, ''))
    }
  }
  const data = dataLines.join('\n')
  if (!data) {
    return
  }
  if (eventName === 'delta') {
    onDelta(data)
  } else if (eventName === 'error') {
    throw new Error(data)
  } else if (eventName === 'done') {
    onDone(JSON.parse(data) as AskResult)
  }
}

/** 旧会话标识保留用于历史展示。新工作区问答绑定所选知识库。 */
export const QA_ALL_DOCUMENTS = '__ALL__'
export const QA_KNOWLEDGE_BASE_PREFIX = '__KB__:'

const ASK_TIMEOUT_MS = 180_000

async function askStream(
  url: string,
  question: string,
  topK: number,
  sessionId: string | null | undefined,
  onDelta: (text: string) => void,
  knowledgeBaseId?: string,
): Promise<AskResult> {
  const controller = new AbortController()
  const timeout = setTimeout(() => controller.abort(), ASK_TIMEOUT_MS)
  let reader: ReadableStreamDefaultReader<Uint8Array> | undefined
  try {
    const response = await apiFetch(url, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream',
      },
      body: JSON.stringify({ question, topK, sessionId: sessionId ?? null, knowledgeBaseId }),
      signal: controller.signal,
    })
    if (!response.ok) {
      await parseApiError(response)
    }
    reader = response.body?.getReader()
    if (!reader) {
      throw new Error('浏览器不支持流式响应')
    }

    let doneResult: AskResult | null = null
    const decoder = new TextDecoder()
    let buffer = ''
    const consume = () => {
      // SSE permits both LF and CRLF, including delimiters split across reads.
      const delimiter = /\r?\n\r?\n/
      let match = delimiter.exec(buffer)
      while (match) {
        const block = buffer.slice(0, match.index)
        buffer = buffer.slice(match.index + match[0].length)
        parseSseBlock(block.replace(/\r\n/g, '\n'), onDelta, (result) => {
          doneResult = result
        })
        if (doneResult) return
        match = delimiter.exec(buffer)
      }
    }
    while (!doneResult) {
      const { done, value } = await reader.read()
      buffer += decoder.decode(value, { stream: !done })
      consume()
      if (done) {
        if (!doneResult && buffer.trim()) {
          parseSseBlock(buffer.replace(/\r\n/g, '\n'), onDelta, (result) => {
            doneResult = result
          })
        }
        break
      }
    }
    if (!doneResult) {
      throw new Error('流式问答中断，请重试')
    }
    return doneResult
  } catch (error) {
    if (controller.signal.aborted) {
      throw new Error('问答等待超时，请检查 Ollama 模型服务是否运行后重试')
    }
    throw error
  } finally {
    clearTimeout(timeout)
    if (reader) {
      await reader.cancel().catch(() => {})
      reader.releaseLock()
    }
  }
}

export async function askKnowledgeBaseStream(
  question: string,
  topK: number,
  sessionId: string | null | undefined,
  onDelta: (text: string) => void,
  knowledgeBaseId?: string,
): Promise<AskResult> {
  return askStream('/api/qa/ask/stream', question, topK, sessionId, onDelta, knowledgeBaseId)
}

export async function askDocumentStream(
  documentId: string,
  question: string,
  topK: number,
  sessionId: string | null | undefined,
  onDelta: (text: string) => void,
): Promise<AskResult> {
  return askStream(`/api/documents/${documentId}/ask/stream`, question, topK, sessionId, onDelta)
}
