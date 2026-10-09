import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'
import ts from 'typescript'

const compile = (source) => ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
}).outputText
const moduleUrl = (source) => `data:text/javascript;base64,${Buffer.from(source).toString('base64')}`
const http = moduleUrl(compile(await readFile(new URL('../src/api/http.ts', import.meta.url), 'utf8')))
const source = compile(await readFile(new URL('../src/api/qa.ts', import.meta.url), 'utf8'))
const { askKnowledgeBaseStream, askDocumentStream } = await import(moduleUrl(source.replace("'./http'", JSON.stringify(http))))
const encoder = new TextEncoder()

test('selected knowledge base is sent explicitly with the session and question', async (t) => {
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    assert.equal(url, '/api/qa/ask/stream')
    assert.deepEqual(JSON.parse(options.body), {
      question: '出差流程？', topK: 5, sessionId: 'session-a', knowledgeBaseId: 'company-a',
    })
    return streamResponse('event:done\ndata:{"documentId":"__KB__:company-a","answer":"结果"}\n\n')
  })
  const result = await askKnowledgeBaseStream('出差流程？', 5, 'session-a', () => {}, 'company-a')
  assert.equal(result.documentId, '__KB__:company-a')
})

function streamResponse(text, { leaveOpen = false, splitBytes = false } = {}) {
  return new Response(new ReadableStream({
    start(controller) {
      const bytes = encoder.encode(text)
      if (splitBytes) {
        for (const byte of bytes) controller.enqueue(Uint8Array.of(byte))
      } else {
        controller.enqueue(bytes)
      }
      if (!leaveOpen) controller.close()
    },
  }), { headers: { 'Content-Type': 'text/event-stream' } })
}

for (const [name, ask] of [
  ['knowledge base', (onDelta) => askKnowledgeBaseStream('测试', 5, null, onDelta)],
  ['document', (onDelta) => askDocumentStream('doc', '测试', 5, null, onDelta)],
]) {
  test(`${name}: exposes backend errors immediately while connection is open`, async (t) => {
    t.mock.method(globalThis, 'fetch', async () => streamResponse('event:error\ndata:模型服务不可用\n\n', { leaveOpen: true }))
    await assert.rejects(ask(() => {}), /模型服务不可用/)
  })

  test(`${name}: parses fragmented UTF-8 and CRLF and completes before connection closes`, async (t) => {
    t.mock.method(globalThis, 'fetch', async () => streamResponse(
      'event:delta\r\ndata:你好 \r\n\r\nevent:delta\r\ndata:世界\r\n\r\nevent:done\r\ndata:{"answer":"你好 世界"}\r\n\r\n',
      { leaveOpen: true, splitBytes: true },
    ))
    let text = ''
    const result = await ask((delta) => { text += delta })
    assert.equal(text, '你好 世界')
    assert.equal(result.answer, text)
  })

  test(`${name}: reports interrupted streams`, async (t) => {
    t.mock.method(globalThis, 'fetch', async () => streamResponse('event:delta\ndata:部分答案\n\n'))
    await assert.rejects(ask(() => {}), /中断/)
  })

  test(`${name}: aborts stalled reads and reports timeout`, async (t) => {
    const schedule = globalThis.setTimeout
    t.mock.method(globalThis, 'setTimeout', (callback) => schedule(callback, 10))
    t.mock.method(globalThis, 'fetch', async (_url, { signal }) => new Response(new ReadableStream({
      start(controller) {
        signal.addEventListener('abort', () => controller.error(new DOMException('Aborted', 'AbortError')))
      },
    })))
    await assert.rejects(ask(() => {}), /等待超时/)
  })
}
