<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listDocuments, type DocumentSummary } from '../api/documents'
import { listAccessibleKnowledgeBases, type KnowledgeBaseSummary } from '../api/knowledgeBases'
import {
  askDocumentStream,
  askKnowledgeBaseStream,
  QA_ALL_DOCUMENTS,
  QA_KNOWLEDGE_BASE_PREFIX,
  type AskEvidence,
  type AskResult,
} from '../api/qa'
import type { QaMessageSummary } from '../api/qaHistory'
import { createFeedback, type FeedbackCategory } from '../api/feedback'
import { useAuthStore } from '../stores/auth'
import {
  getQaMessage,
  getQaMessageEvidences,
  getQaSession,
  listQaSessions,
  type QaMessageDetail,
  type QaSessionDetail,
  type QaSessionSummary,
} from '../api/qaHistory'

const auth = useAuthStore()

const documents = ref<DocumentSummary[]>([])
const knowledgeBases = ref<KnowledgeBaseSummary[]>([])
const selectedKnowledgeBaseId = ref('')
const selectedId = ref('')
const question = ref('')
const asking = ref(false)
const result = ref<AskResult | null>(null)
const errorMessage = ref('')
const loadingList = ref(false)

const currentSessionId = ref<string | null>(null)
const sessions = ref<QaSessionSummary[]>([])
const loadingSessions = ref(false)
const selectedHistorySession = ref<QaSessionDetail | null>(null)
const loadingSessionDetail = ref(false)
const loadingHistoryDetail = ref(false)
const selectedHistoryMessageId = ref<string | null>(null)
/** 从历史侧栏同步文档时，勿触发「换文档清会话」 */
const suppressDocumentSessionReset = ref(false)
const feedbackDialogVisible = ref(false)
const feedbackCategory = ref<FeedbackCategory>('WRONG_ANSWER')
const feedbackDescription = ref('')
const submittingFeedback = ref(false)

interface ChatBubble {
  key: string
  role: 'user' | 'assistant'
  text: string
  pending?: boolean
  streaming?: boolean
  messageId?: string
  sessionId?: string
  restricted?: boolean
}

const chatMessages = ref<ChatBubble[]>([])
const chatScrollRef = ref<HTMLElement | null>(null)

const historyMessage = ref<QaMessageDetail | null>(null)
const historyEvidences = ref<AskEvidence[]>([])
const historyCandidates = ref<AskEvidence[]>([])

const selectedDocument = computed(
  () => documents.value.find((doc) => doc.id === selectedId.value) ?? null,
)

const adminHistoryUsesWorkspace = computed(() => auth.isAdmin.value && selectedHistorySession.value !== null
  && (selectedHistorySession.value.documentId.startsWith(QA_KNOWLEDGE_BASE_PREFIX)
    || selectedHistorySession.value.documentId === QA_ALL_DOCUMENTS))
const adminHistoryScopeLabel = computed(() => {
  const session = selectedHistorySession.value
  if (!session) return ''
  if (session.documentId.startsWith(QA_KNOWLEDGE_BASE_PREFIX)) return `知识库：${session.originalFilename}`
  if (session.documentId === QA_ALL_DOCUMENTS) return '当时可访问的全部已发布资料'
  return `文档：${session.originalFilename}`
})

const indexRangeText = computed(() => {
  const doc = selectedDocument.value
  if (!doc || doc.indexStartPage == null || doc.indexEndPage == null) {
    return '—'
  }
  return `第 ${doc.indexStartPage}–${doc.indexEndPage} 页`
})

const activeFeedbackBubble = computed(() => {
  const bubbles = chatMessages.value.filter((b) => b.role === 'assistant' && b.messageId)
  return bubbles[bubbles.length - 1] ?? null
})

async function scrollChatToBottom() {
  await nextTick()
  const el = chatScrollRef.value
  if (el) {
    el.scrollTop = el.scrollHeight
  }
}

const indexedDocuments = computed(() =>
  documents.value.filter(
    (doc) =>
      doc.indexStatus === 'INDEXED' &&
      doc.chunkCount > 0 &&
      doc.publishStatus === 'PUBLISHED',
  ),
)
const queryableKnowledgeBases = computed(() => knowledgeBases.value.filter(
  (kb) => kb.status === 'ENABLED' && indexedDocuments.value.some((doc) => doc.knowledgeBaseId === kb.id),
))
const selectedKnowledgeBaseIsQueryable = computed(() => queryableKnowledgeBases.value.some(
  (kb) => kb.id === selectedKnowledgeBaseId.value,
))
const legacyHistorySelected = computed(() => !auth.isAdmin.value && selectedHistorySession.value !== null
  && !selectedHistorySession.value.documentId.startsWith(QA_KNOWLEDGE_BASE_PREFIX))

function formatTime(iso: string) {
  return new Date(iso).toLocaleString('zh-CN')
}

function documentOptionLabel(doc: DocumentSummary) {
  if (auth.isAdmin.value) {
    return `${doc.originalFilename}（片段 ${doc.chunkCount} · 页 ${doc.indexStartPage}-${doc.indexEndPage}）`
  }
  return doc.originalFilename
}

function groundedLabel(grounded: boolean, status?: string) {
  if (status === 'ANSWER_VALIDATION_FAILED') return '条件核验未通过'
  if (auth.isAdmin.value) {
    return grounded ? '已生成' : '依据不足/拒答'
  }
  return grounded ? '已回答' : '暂未找到足够依据'
}

async function refreshList() {
  loadingList.value = true
  errorMessage.value = ''
  try {
    const [docs, bases] = await Promise.all([listDocuments(), listAccessibleKnowledgeBases()])
    documents.value = docs
    knowledgeBases.value = bases
    if (!queryableKnowledgeBases.value.some((kb) => kb.id === selectedKnowledgeBaseId.value)) {
      selectedKnowledgeBaseId.value = queryableKnowledgeBases.value.length === 1
        ? queryableKnowledgeBases.value[0].id : ''
    }
    if (!selectedId.value && indexedDocuments.value.length > 0) {
      selectedId.value = indexedDocuments.value[0].id
    }
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载文档失败'
    ElMessage.error(errorMessage.value)
  } finally {
    loadingList.value = false
  }
}

async function refreshSessions() {
  loadingSessions.value = true
  try {
    sessions.value = await listQaSessions()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载历史失败')
  } finally {
    loadingSessions.value = false
  }
}

function syncSelectedDocumentFromSession(detail: QaSessionDetail) {
  if (detail.documentId.startsWith(QA_KNOWLEDGE_BASE_PREFIX)) {
    selectedKnowledgeBaseId.value = detail.documentId.slice(QA_KNOWLEDGE_BASE_PREFIX.length)
    return
  }
  if (detail.documentId === QA_ALL_DOCUMENTS) {
    if (!auth.isAdmin.value) {
      return
    }
    const stillValid = indexedDocuments.value.some((doc) => doc.id === selectedId.value)
    if (!stillValid && indexedDocuments.value.length > 0) {
      selectedId.value = indexedDocuments.value[0].id
    }
    return
  }
  const exists = indexedDocuments.value.some((doc) => doc.id === detail.documentId)
  if (exists) {
    selectedId.value = detail.documentId
    selectedKnowledgeBaseId.value = selectedDocument.value?.knowledgeBaseId ?? ''
  } else if (auth.isAdmin.value && indexedDocuments.value.length > 0) {
    selectedId.value = indexedDocuments.value[0].id
  }
}

function startNewSession() {
  currentSessionId.value = null
  selectedHistorySession.value = null
  selectedHistoryMessageId.value = null
  result.value = null
  question.value = ''
  errorMessage.value = ''
  chatMessages.value = []
  historyMessage.value = null
  historyEvidences.value = []
  historyCandidates.value = []
}

function onDocumentSelectChange() {
  if (suppressDocumentSessionReset.value) {
    return
  }
  if (currentSessionId.value) {
    startNewSession()
  } else {
    result.value = null
    selectedHistoryMessageId.value = null
    errorMessage.value = ''
    chatMessages.value = []
    historyMessage.value = null
    historyEvidences.value = []
    historyCandidates.value = []
  }
}

function chatBubbleFromSessionMessage(sessionId: string, message: QaMessageSummary): ChatBubble[] {
  const assistantText = message.accessRestricted
    ? message.restrictionReason || '内容暂不可展示'
    : message.answerPreview || '—'
  return [
    { key: `u-${message.id}`, role: 'user', text: message.question },
    {
      key: message.id,
      role: 'assistant',
      text: assistantText,
      messageId: message.id,
      sessionId,
      restricted: message.accessRestricted,
    },
  ]
}

async function populateChatFromSession(detail: QaSessionDetail) {
  chatMessages.value = detail.messages.flatMap((m) => chatBubbleFromSessionMessage(detail.id, m))
  await scrollChatToBottom()
  const upgrades = detail.messages
    .filter((m) => !m.accessRestricted)
    .map(async (m) => {
      try {
        const full = await getQaMessage(detail.id, m.id)
        const idx = chatMessages.value.findIndex((b) => b.key === m.id)
        if (idx >= 0) {
          chatMessages.value[idx] = { ...chatMessages.value[idx], text: full.answer }
        }
      } catch {
        /* keep preview */
      }
    })
  await Promise.all(upgrades)
  await scrollChatToBottom()
}

async function loadHistoryMessage(sessionId: string, messageId: string) {
  loadingHistoryDetail.value = true
  selectedHistoryMessageId.value = messageId
  try {
    const [message, evidences] = await Promise.all([
      getQaMessage(sessionId, messageId),
      getQaMessageEvidences(sessionId, messageId),
    ])
    historyMessage.value = message
    historyEvidences.value = evidences.evidences
    historyCandidates.value = evidences.candidates
    result.value = null
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载历史消息失败')
  } finally {
    loadingHistoryDetail.value = false
  }
}

async function refreshSessionSidebar(sessionId: string, clearMainPanel = true) {
  loadingSessionDetail.value = true
  suppressDocumentSessionReset.value = true
  try {
    const detail = await getQaSession(sessionId)
    selectedHistorySession.value = detail
    currentSessionId.value = sessionId
    syncSelectedDocumentFromSession(detail)
    if (clearMainPanel) {
      selectedHistoryMessageId.value = null
      result.value = null
      historyMessage.value = null
      historyEvidences.value = []
      historyCandidates.value = []
    }
    return detail
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载会话失败')
    return null
  } finally {
    await nextTick()
    suppressDocumentSessionReset.value = false
    loadingSessionDetail.value = false
  }
}

async function loadSessionHistory(sessionId: string) {
  errorMessage.value = ''
  const detail = await refreshSessionSidebar(sessionId, true)
  if (!detail) {
    return
  }
  if (auth.isAdmin.value) {
    if (detail.messages.length > 0) {
      const last = detail.messages[detail.messages.length - 1]
      await loadHistoryMessage(detail.id, last.id)
    }
    return
  }
  await populateChatFromSession(detail)
}

function sessionIdForAsk(): string | null {
  if (auth.isAdmin.value) {
    return selectedHistorySession.value?.documentId === selectedId.value ? currentSessionId.value : null
  }
  if (!currentSessionId.value) {
    return null
  }
  if (selectedHistorySession.value?.documentId === QA_KNOWLEDGE_BASE_PREFIX + selectedKnowledgeBaseId.value) {
    return currentSessionId.value
  }
  return null
}

async function submitQuestion() {
  if (asking.value) {
    return
  }
  if (legacyHistorySelected.value) {
    ElMessage.warning('此历史会话使用旧资料范围，请点击「新问题」后咨询所选企业')
    return
  }
  if (
    auth.isAdmin.value &&
    (!selectedId.value ||
      selectedId.value === QA_ALL_DOCUMENTS ||
      !indexedDocuments.value.some((doc) => doc.id === selectedId.value))
  ) {
    ElMessage.warning('请先选择已建立索引的文档')
    return
  }
  if (!auth.isAdmin.value && !selectedKnowledgeBaseIsQueryable.value) {
    ElMessage.warning('请先选择可咨询的企业知识库')
    return
  }
  if (!question.value.trim()) {
    ElMessage.warning('请输入问题')
    return
  }
  const q = question.value.trim()
  question.value = ''
  errorMessage.value = ''

  if (auth.isAdmin.value) {
    asking.value = true
    historyMessage.value = null
    historyEvidences.value = []
    historyCandidates.value = []
    result.value = {
      documentId: selectedId.value,
      question: q,
      answer: '',
      grounded: false,
      status: 'GENERATING',
      chatModel: '…',
      embeddingModel: '…',
      indexStartPage: selectedDocument.value?.indexStartPage ?? null,
      indexEndPage: selectedDocument.value?.indexEndPage ?? null,
      candidateCount: 0,
      citedCount: 0,
      retrievalMs: 0,
      generationMs: 0,
      totalMs: 0,
      candidates: [],
      evidences: [],
      contextTurnCount: 0,
      sessionId: currentSessionId.value,
      messageId: null,
    }
    try {
      const final = await askDocumentStream(
        selectedId.value,
        q,
        5,
        sessionIdForAsk(),
        (delta) => {
          if (result.value) {
            result.value = { ...result.value, answer: result.value.answer + delta }
          }
        },
      )
      result.value = final
      if (final.sessionId) {
        currentSessionId.value = final.sessionId
      }
      await refreshSessions()
      if (currentSessionId.value) {
        await refreshSessionSidebar(currentSessionId.value, false)
      }
    } catch (error) {
      errorMessage.value = error instanceof Error ? error.message : '问答失败'
      result.value = null
      ElMessage.error(errorMessage.value)
    } finally {
      asking.value = false
    }
    return
  }

  asking.value = true
  const assistantKey = `pending-${Date.now()}`
  chatMessages.value.push({ key: `u-${assistantKey}`, role: 'user', text: q })
  chatMessages.value.push({
    key: assistantKey,
    role: 'assistant',
    text: '',
    pending: true,
    streaming: true,
    sessionId: sessionIdForAsk() ?? undefined,
  })
  await scrollChatToBottom()

  const onDelta = (delta: string) => {
        const idx = chatMessages.value.findIndex((b) => b.key === assistantKey)
        if (idx < 0) {
          return
        }
        const bubble = chatMessages.value[idx]
        chatMessages.value[idx] = {
          ...bubble,
          pending: false,
          text: bubble.text + delta,
        }
    void scrollChatToBottom()
  }

  try {
    const final = await askKnowledgeBaseStream(q, 5, sessionIdForAsk(), onDelta, selectedKnowledgeBaseId.value)
    const idx = chatMessages.value.findIndex((b) => b.key === assistantKey)
    if (idx >= 0) {
      chatMessages.value[idx] = {
        key: final.messageId ?? assistantKey,
        role: 'assistant',
        text: final.answer,
        messageId: final.messageId ?? undefined,
        sessionId: final.sessionId ?? undefined,
        streaming: false,
        pending: false,
      }
    }
    if (final.sessionId) {
      currentSessionId.value = final.sessionId
    }
    await refreshSessions()
    if (currentSessionId.value) {
      await refreshSessionSidebar(currentSessionId.value, false)
    }
    await scrollChatToBottom()
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '问答失败'
    chatMessages.value = chatMessages.value.filter((b) => b.key !== assistantKey)
    ElMessage.error(errorMessage.value)
  } finally {
    asking.value = false
  }
}

function onComposerKeydown(event: KeyboardEvent) {
  if (event.key === 'Enter' && !event.shiftKey) {
    event.preventDefault()
    void submitQuestion()
  }
}

function feedbackTarget() {
  if (historyMessage.value && selectedHistorySession.value) {
    return {
      sessionId: selectedHistorySession.value.id,
      messageId: historyMessage.value.id,
    }
  }
  const bubble = activeFeedbackBubble.value
  if (bubble?.sessionId && bubble.messageId) {
    return { sessionId: bubble.sessionId, messageId: bubble.messageId }
  }
  if (result.value?.sessionId && result.value.messageId) {
    return {
      sessionId: result.value.sessionId,
      messageId: result.value.messageId,
    }
  }
  return null
}

async function submitFeedback() {
  const target = feedbackTarget()
  if (!target) return
  submittingFeedback.value = true
  try {
    await createFeedback({
      sessionId: target.sessionId,
      messageId: target.messageId,
      category: feedbackCategory.value,
      description: feedbackDescription.value.trim(),
    })
    ElMessage.success('反馈已提交')
    feedbackDialogVisible.value = false
    feedbackDescription.value = ''
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '提交反馈失败')
  } finally {
    submittingFeedback.value = false
  }
}

onMounted(() => {
  void refreshList()
  void refreshSessions()
})
</script>

<template>
  <div class="qa-page">
    <div class="qa-layout">
      <el-card
        shadow="never"
        class="history-card glass-panel"
        v-loading="loadingSessions || loadingSessionDetail"
      >
        <template #header>
          <div class="card-header history-card__header">
            <span class="history-card__title">
              {{ auth.isAdmin.value ? '我的问答历史' : '历史会话' }}
            </span>
            <el-button
              size="small"
              text
              type="primary"
              class="history-card__new"
              @click="startNewSession"
            >
              {{ auth.isAdmin.value ? '新会话' : '新问题' }}
            </el-button>
          </div>
        </template>

        <div class="history-card__body">
          <p v-if="auth.isAdmin.value && currentSessionId" class="hint history-hint">
            当前会话 ID：{{ currentSessionId.slice(0, 8) }}…
          </p>

          <el-empty v-if="sessions.length === 0" class="history-empty" description="暂无历史记录" />
          <div v-else class="history-card__lists">
            <div class="history-sessions">
              <div
                v-for="item in sessions"
                :key="item.id"
                class="session-item"
                :class="{ active: item.id === currentSessionId }"
                @click="loadSessionHistory(item.id)"
              >
                <div class="session-title">{{ item.title }}</div>
                <div class="session-meta">
                  {{ item.originalFilename }} · {{ item.messageCount }} 条 ·
                  {{ formatTime(item.updatedAt) }}
                </div>
              </div>
            </div>

            <div
              v-if="auth.isAdmin.value && selectedHistorySession"
              class="session-messages history-messages"
            >
              <div class="evidence-title">会话消息</div>
              <el-empty
                v-if="selectedHistorySession.messages.length === 0"
                description="会话暂无消息"
              />
              <div v-else class="history-messages__list">
                <div
                  v-for="msg in selectedHistorySession.messages"
                  :key="msg.id"
                  class="message-item"
                  :class="{ active: msg.id === selectedHistoryMessageId }"
                  @click="loadHistoryMessage(selectedHistorySession.id, msg.id)"
                >
                  <div class="message-q">{{ msg.question }}</div>
                  <div v-if="msg.accessRestricted" class="message-a restricted">
                    {{ msg.restrictionReason || '内容暂不可展示' }}
                  </div>
                  <div v-else class="message-a">{{ msg.answerPreview || '—' }}</div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </el-card>

      <!-- 管理员：经典问答 + 同屏调试信息 -->
      <div v-if="auth.isAdmin.value" class="qa-main admin-workspace glass-panel" v-loading="loadingHistoryDetail">
        <div class="admin-workspace__form" v-loading="loadingList">
          <div class="admin-form-head">
            <span class="admin-form-head__title">智能问答</span>
            <el-tag type="info" size="small">{{ historyMessage ? '历史回答' : '仅依据所选文档索引' }}</el-tag>
          </div>
          <p v-if="selectedHistorySession" class="hint">历史检索范围：{{ adminHistoryScopeLabel }}</p>
          <el-alert
            v-if="indexedDocuments.length === 0 && !loadingList"
            type="warning"
            :closable="false"
            show-icon
            class="admin-form-alert"
            title="暂无已索引文档，请先在「文档」页完成索引与发布。"
          />
          <div class="admin-form-row admin-form-row--controls">
            <span v-if="adminHistoryUsesWorkspace" class="hint">新提问文档</span>
            <el-select
              v-model="selectedId"
              class="admin-control admin-control--grow"
              placeholder="请选择已索引文档"
              :disabled="asking || indexedDocuments.length === 0"
              @change="onDocumentSelectChange"
            >
              <el-option
                v-for="doc in indexedDocuments"
                :key="doc.id"
                :label="documentOptionLabel(doc)"
                :value="doc.id"
              />
            </el-select>
          </div>
          <p class="hint admin-form-hint admin-form-hint--inline">{{ adminHistoryUsesWorkspace ? '新提问文档页码' : '索引页码' }}：{{ indexRangeText }}</p>
          <div class="admin-form-row admin-form-row--controls">
            <el-input
              v-model="question"
              class="admin-control admin-control--grow"
              placeholder="输入问题，Enter 发送"
              :disabled="asking || indexedDocuments.length === 0"
              @keydown="onComposerKeydown"
            />
            <el-button
              type="primary"
              class="admin-control admin-control--btn"
              :loading="asking"
              :disabled="asking || !selectedId || !question.trim() || indexedDocuments.length === 0"
              @click="submitQuestion"
            >
              {{ asking ? '生成中…' : '提问' }}
            </el-button>
          </div>
          <el-alert
            v-if="errorMessage"
            class="admin-form-alert"
            type="danger"
            :closable="false"
            show-icon
            :title="errorMessage"
          />
        </div>

        <div class="admin-workspace__detail">
          <template v-if="historyMessage && !asking && !result">
            <div class="admin-detail-head">
              <span>历史记录</span>
              <div class="meta-tags">
                <el-tag v-if="historyMessage.status === 'ANSWER_VALIDATION_FAILED'" type="warning" size="small">条件核验未通过</el-tag>
                <el-tag type="info" size="small">{{ formatTime(historyMessage.createdAt) }}</el-tag>
                <el-button
                  v-if="!historyMessage.accessRestricted && feedbackTarget()"
                  size="small"
                  @click="feedbackDialogVisible = true"
                >
                  反馈
                </el-button>
              </div>
            </div>
            <el-alert
              v-if="historyMessage.accessRestricted"
              type="warning"
              :closable="false"
              show-icon
              :title="historyMessage.restrictionReason || '当前无权查看历史内容'"
            />
            <template v-else>
              <p class="admin-detail-q">{{ historyMessage.question }}</p>
              <div class="answer-box answer-box--compact">{{ historyMessage.answer }}</div>
              <div class="admin-evidence-grid">
                <div class="admin-evidence-col">
                  <div class="evidence-title">引用来源</div>
                  <el-empty v-if="historyEvidences.length === 0" description="无引用" />
                  <el-collapse v-else class="admin-collapse">
                    <el-collapse-item
                      v-for="item in historyEvidences"
                      :key="`hist-ev-${item.chunkId}`"
                      :title="`[${item.citation}] 第 ${item.pageNumber} 页`"
                    >
                      <p class="hint">来源：{{ item.originalFilename }}</p>
                      <el-input type="textarea" :rows="4" readonly :model-value="item.text" />
                    </el-collapse-item>
                  </el-collapse>
                </div>
                <div class="admin-evidence-col">
                  <div class="evidence-title">检索候选</div>
                  <el-empty v-if="historyCandidates.length === 0" description="无候选" />
                  <el-collapse v-else class="admin-collapse">
                    <el-collapse-item
                      v-for="item in historyCandidates"
                      :key="`hist-cand-${item.chunkId}`"
                      :title="`候选 [${item.citation}] 第 ${item.pageNumber} 页`"
                    >
                      <p class="hint">来源：{{ item.originalFilename }}</p>
                      <el-input type="textarea" :rows="3" readonly :model-value="item.text" />
                    </el-collapse-item>
                  </el-collapse>
                </div>
              </div>
            </template>
          </template>

          <template v-else-if="result">
            <div class="admin-detail-head">
              <span>回答</span>
              <div class="meta-tags">
                <el-tag v-if="asking" type="primary" size="small">生成中…</el-tag>
                <el-tag v-else :type="result.grounded ? 'success' : 'warning'" size="small">
                  {{ groundedLabel(result.grounded, result.status) }}
                </el-tag>
                <el-tag v-if="!asking" type="info" size="small">总 {{ result.totalMs }} ms</el-tag>
                <el-tag v-if="!asking" size="small" effect="plain">
                  检索 {{ result.retrievalMs }} / 生成 {{ result.generationMs }} ms
                </el-tag>
                <el-button
                  v-if="result.sessionId && result.messageId"
                  size="small"
                  @click="feedbackDialogVisible = true"
                >
                  反馈
                </el-button>
              </div>
            </div>
            <p class="admin-detail-q">{{ result.question }}</p>
            <div
              class="answer-box answer-box--compact"
              :class="{ 'streaming-cursor': asking && result.answer }"
            >
              {{ result.answer || (asking ? '正在生成…' : '') }}
            </div>
            <div v-if="!asking" class="admin-evidence-grid">
              <div class="admin-evidence-col">
                <div class="evidence-title">引用来源</div>
                <el-empty
                  v-if="result.evidences.length === 0"
                  :description="result.grounded ? '无引用编号' : '依据不足'"
                />
                <el-collapse v-else class="admin-collapse">
                  <el-collapse-item
                    v-for="item in result.evidences"
                    :key="`res-ev-${item.chunkId}`"
                    :title="`[${item.citation}] 第 ${item.pageNumber} 页`"
                  >
                    <p class="hint">来源：{{ item.originalFilename }}</p>
                      <el-input type="textarea" :rows="4" readonly :model-value="item.text" />
                  </el-collapse-item>
                </el-collapse>
              </div>
              <div class="admin-evidence-col">
                <div class="evidence-title">检索候选</div>
                <el-empty v-if="result.candidates.length === 0" description="无候选" />
                <el-collapse v-else class="admin-collapse">
                  <el-collapse-item
                    v-for="item in result.candidates"
                    :key="`res-cand-${item.chunkId}`"
                    :title="`候选 [${item.citation}] 第 ${item.pageNumber} 页`"
                  >
                    <p class="hint">来源：{{ item.originalFilename }}</p>
                      <el-input type="textarea" :rows="3" readonly :model-value="item.text" />
                  </el-collapse-item>
                </el-collapse>
              </div>
            </div>
          </template>

          <el-empty v-else description="选择文档并提问，或从左侧历史中选择一条消息" />
        </div>
      </div>

      <!-- 员工：对话式界面 -->
      <div v-else class="qa-main chat-shell glass-panel" v-loading="loadingList">
        <header class="chat-toolbar chat-toolbar--minimal">
          <el-select
            v-model="selectedKnowledgeBaseId"
            placeholder="选择本次咨询的企业知识库"
            aria-label="本次咨询的企业知识库"
            :disabled="asking || queryableKnowledgeBases.length === 0"
            class="chat-doc-select"
            @change="onDocumentSelectChange"
          >
            <el-option v-for="kb in queryableKnowledgeBases" :key="kb.id" :label="kb.name" :value="kb.id" />
          </el-select>
          <el-button
            v-if="feedbackTarget()"
            size="small"
            type="primary"
            class="chat-feedback-btn"
            @click="feedbackDialogVisible = true"
          >
            反馈本条
          </el-button>
        </header>

        <el-alert v-if="legacyHistorySelected" type="info" :closable="false" show-icon
          :title="`历史范围：${selectedHistorySession?.originalFilename}。此会话仅供查看，请点击「新问题」后咨询所选企业。`" />

        <div ref="chatScrollRef" class="chat-messages">
          <div v-if="chatMessages.length === 0" class="chat-welcome">
            <div class="chat-welcome__mark">EQ</div>
            <h3 class="chat-welcome__title">企业制度智能问答</h3>
            <p class="chat-welcome__sub">依据所选企业知识库中的制度作答，引用可追溯</p>
            <el-alert
              v-if="indexedDocuments.length === 0 && !loadingList"
              class="chat-welcome__alert"
              type="warning"
              :closable="false"
              show-icon
              title="暂无可咨询的制度资料，请联系管理员完成发布与索引。"
            />
          </div>
          <div
            v-for="bubble in chatMessages"
            :key="bubble.key"
            class="chat-row"
            :class="bubble.role === 'user' ? 'chat-row--user' : 'chat-row--assistant'"
          >
            <div
              class="chat-bubble"
              :class="{
                'chat-bubble--user': bubble.role === 'user',
                'chat-bubble--assistant': bubble.role === 'assistant',
                'chat-bubble--restricted': bubble.restricted,
              }"
            >
              <template v-if="bubble.pending && !bubble.text">
                <span class="typing-dots" aria-label="正在回复"><span /><span /><span /></span>
              </template>
              <span
                v-else
                class="chat-bubble__text"
                :class="{ 'streaming-cursor': bubble.streaming && bubble.text }"
              >{{ bubble.text }}</span>
            </div>
          </div>
        </div>

        <footer class="chat-composer">
          <div class="chat-composer__input">
            <el-input
              v-model="question"
              type="textarea"
              :autosize="{ minRows: 1, maxRows: 4 }"
              placeholder="输入您的问题…"
              :disabled="asking || !selectedKnowledgeBaseIsQueryable || legacyHistorySelected"
              @keydown="onComposerKeydown"
            />
          </div>
          <el-button
            type="primary"
            class="chat-send"
            :loading="asking"
            :disabled="asking || !selectedKnowledgeBaseIsQueryable || legacyHistorySelected || !question.trim()"
            @click="submitQuestion"
          >
            发送
          </el-button>
        </footer>

        <el-alert
          v-if="errorMessage"
          class="chat-error"
          type="danger"
          :closable="false"
          show-icon
          :title="errorMessage"
        />

      </div>
    </div>

    <el-dialog v-model="feedbackDialogVisible" title="提交问答反馈" width="480px">
      <el-form label-position="top">
        <el-form-item label="问题分类">
          <el-select v-model="feedbackCategory" style="width: 100%">
            <el-option label="回答错误" value="WRONG_ANSWER" />
            <el-option label="内容不完整" value="INCOMPLETE" />
            <el-option label="引用不符" value="CITATION_MISMATCH" />
            <el-option label="其他" value="OTHER" />
          </el-select>
        </el-form-item>
        <el-form-item label="补充说明">
          <el-input v-model="feedbackDescription" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="feedbackDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submittingFeedback" @click="submitFeedback">
          提交
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.qa-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
  flex: 1;
  min-height: 0;
  height: 100%;
  width: 100%;
  min-width: 0;
}

.employee-hero {
  padding: 22px 26px;
  border-radius: var(--eq-radius-lg);
}

.employee-hero__title {
  margin: 0 0 8px;
  font-size: 22px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--eq-text);
}

.employee-hero__sub {
  margin: 0;
  max-width: 640px;
  font-size: 14px;
  line-height: 1.65;
  color: var(--eq-text-secondary);
}

.employee-question {
  margin: 0 0 12px;
  font-size: 15px;
  font-weight: 600;
  line-height: 1.5;
  color: var(--eq-text);
}

.employee-context {
  margin: 0 0 12px;
}

.qa-layout {
  display: grid;
  grid-template-columns: minmax(280px, min(22vw, 380px)) minmax(0, 1fr);
  gap: var(--eq-section-gap, 24px);
  align-items: stretch;
  flex: 1;
  min-height: 0;
  height: 100%;
  width: 100%;
}

@media (max-width: 960px) {
  .qa-layout {
    grid-template-columns: 1fr;
  }
}

.history-card {
  margin-bottom: 0;
  height: 100%;
  min-height: 0;
  min-width: 0;
  display: flex;
  flex-direction: column;
  border-radius: var(--eq-radius-lg);
  border: none;
}

.history-card.glass-panel {
  background: var(--eq-glass-bg, rgba(255, 255, 255, 0.72));
}

.history-card__header {
  width: 100%;
}

.history-card__title {
  font-weight: 600;
  font-size: 15px;
  color: var(--eq-text);
}

.history-card__new {
  font-weight: 600;
  padding: 4px 8px;
}

.history-card :deep(.el-card__header) {
  flex-shrink: 0;
  padding: 14px 16px;
}

.history-card :deep(.el-card__body) {
  flex: 1;
  min-height: 0;
  padding: 12px 16px 16px;
  display: flex;
  flex-direction: column;
}

.history-card__body {
  display: flex;
  flex-direction: column;
  gap: 10px;
  flex: 1;
  min-height: 0;
}

.history-hint {
  margin: 0;
  flex-shrink: 0;
}

.history-empty {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px 0;
}

.history-card__lists {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.history-sessions {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding-right: 4px;
}

.history-card__lists:has(.history-messages) .history-sessions {
  flex: 0 1 42%;
  max-height: 42%;
}

.history-messages {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  margin-top: 0;
  border-top: 1px solid var(--eq-border);
  padding-top: 10px;
}

.history-messages__list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding-right: 4px;
}

.session-item {
  padding: 12px 14px;
  border: 1px solid var(--eq-border);
  border-radius: var(--eq-radius-sm);
  margin-bottom: 8px;
  cursor: pointer;
  background: rgba(255, 255, 255, 0.9);
  transition: all var(--eq-transition);
}

.session-item:hover {
  border-color: rgba(14, 165, 233, 0.35);
  transform: translateX(2px);
}

.session-item.active {
  border-color: var(--eq-primary);
  background: linear-gradient(135deg, rgba(14, 165, 233, 0.1), rgba(99, 102, 241, 0.06));
  box-shadow: 0 4px 12px rgba(14, 165, 233, 0.12);
}

.session-title {
  font-size: 14px;
  font-weight: 500;
  color: #1f2a37;
  margin-bottom: 4px;
}

.session-meta {
  font-size: 12px;
  color: #6b7280;
}

.session-messages .evidence-title {
  flex-shrink: 0;
  margin-top: 0;
}

.message-item {
  padding: 8px 10px;
  border-radius: 6px;
  margin-bottom: 6px;
  cursor: pointer;
  background: #f9fafb;
  border: 1px solid transparent;
}

.message-item:hover {
  background: #eef2ff;
}

.message-item.active {
  border: 1px solid var(--eq-primary);
  background: linear-gradient(135deg, rgba(14, 165, 233, 0.12), rgba(99, 102, 241, 0.06));
}

.message-q {
  font-size: 13px;
  color: #374151;
  margin-bottom: 4px;
}

.message-a {
  font-size: 12px;
  color: #6b7280;
}

.message-a.restricted {
  color: #b45309;
}

.qa-main {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-height: 0;
  min-width: 0;
  height: 100%;
}

.chat-shell {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  height: 100%;
  max-height: none;
  padding: 0;
  overflow: hidden;
  border-radius: var(--eq-radius-lg);
}

.chat-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  padding: 12px 16px;
  border-bottom: 1px solid var(--eq-border);
  background: rgba(255, 255, 255, 0.65);
}

.chat-doc-select {
  flex: 1;
  min-width: 200px;
  max-width: 420px;
}

.chat-toolbar-hint {
  margin: 0;
  font-size: 12px;
}

.chat-toolbar-actions {
  margin-left: auto;
}

.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 28px 16px 20px;
  background: linear-gradient(180deg, #eef2f7 0%, #f4f6f9 40%, #f8fafc 100%);
}

.chat-messages .chat-row:first-child {
  margin-top: 4px;
}

.chat-welcome {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 280px;
  padding: 32px 24px;
  text-align: center;
}

.chat-welcome__mark {
  width: 64px;
  height: 64px;
  border-radius: 20px;
  background: var(--eq-primary-gradient);
  color: #fff;
  font-weight: 700;
  font-size: 22px;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: var(--eq-primary-shadow);
  margin-bottom: 16px;
}

.chat-welcome__title {
  margin: 0;
  font-size: 18px;
  font-weight: 650;
  color: var(--eq-text);
}

.chat-welcome__sub {
  margin: 10px 0 0;
  font-size: 13px;
  color: var(--eq-text-muted);
}

.chat-welcome__alert {
  margin-top: 20px;
  max-width: 420px;
  text-align: left;
}

.chat-toolbar--minimal {
  justify-content: space-between;
  align-items: center;
  min-height: 44px;
}

.chat-feedback-btn {
  font-weight: 600;
  box-shadow: 0 2px 8px rgba(2, 132, 199, 0.28);
}

.chat-row {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  margin-bottom: 14px;
}

.chat-row--user {
  justify-content: flex-end;
}

.chat-row--assistant {
  justify-content: flex-start;
}

.chat-bubble {
  max-width: min(78%, 520px);
  padding: 10px 14px;
  border-radius: 14px;
  font-size: 15px;
  line-height: 1.55;
  word-break: break-word;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.06);
}

.chat-bubble--user {
  background: var(--eq-primary-gradient);
  color: #fff;
  border: none;
  border-bottom-right-radius: 4px;
  box-shadow: var(--eq-primary-shadow);
}

.chat-bubble--assistant {
  background: var(--eq-surface-solid);
  color: var(--eq-text);
  border: 1px solid var(--eq-border);
  border-bottom-left-radius: 4px;
}

.chat-bubble--clickable {
  cursor: pointer;
}

.chat-bubble--clickable:hover {
  border-color: rgba(14, 165, 233, 0.35);
  box-shadow: 0 2px 10px rgba(99, 102, 241, 0.12);
}

.chat-bubble--active {
  outline: 2px solid rgba(99, 102, 241, 0.35);
}

.chat-bubble--restricted {
  background: #fffbeb;
  border-color: #fcd34d;
}

.chat-bubble__text {
  white-space: pre-wrap;
}

.typing-dots {
  display: inline-flex;
  gap: 4px;
  padding: 4px 2px;
}

.typing-dots span {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--eq-primary);
  opacity: 0.55;
  animation: chat-typing 1.2s ease-in-out infinite;
}

.typing-dots span:nth-child(2) {
  animation-delay: 0.15s;
}

.typing-dots span:nth-child(3) {
  animation-delay: 0.3s;
}

@keyframes chat-typing {
  0%, 80%, 100% {
    opacity: 0.35;
    transform: translateY(0);
  }
  40% {
    opacity: 1;
    transform: translateY(-3px);
  }
}

.chat-composer {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  padding: 12px 14px;
  border-top: 1px solid var(--eq-border);
  background: rgba(255, 255, 255, 0.92);
  flex-shrink: 0;
}

.chat-composer__input {
  flex: 1;
  min-width: 0;
  display: flex;
}

.chat-composer__input :deep(.el-textarea) {
  flex: 1;
}

.chat-composer__input :deep(.el-textarea__inner) {
  min-height: 44px !important;
  max-height: 120px;
  line-height: 1.45;
  border-radius: 12px;
  padding: 10px 12px;
  resize: none;
  box-sizing: border-box;
}

.chat-send {
  flex-shrink: 0;
  height: 44px !important;
  min-height: 44px;
  padding: 0 20px;
  border-radius: 12px !important;
  min-width: 72px;
}

.chat-error {
  margin: 0 14px 12px;
}

.admin-workspace {
  display: flex;
  flex-direction: column;
  gap: 0;
  flex: 1;
  min-height: 0;
  height: 100%;
  padding: 16px 18px 18px;
  border-radius: var(--eq-radius-lg);
  overflow: hidden;
}

.admin-workspace__form {
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding-bottom: 18px;
  margin-bottom: 18px;
  border-bottom: 1px solid var(--eq-border);
}

.admin-form-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.admin-form-head__title {
  font-size: 15px;
  font-weight: 650;
  color: var(--eq-text);
}

.admin-form-row {
  display: flex;
  align-items: stretch;
  gap: 10px;
}

.admin-form-row--controls {
  width: 100%;
}

.admin-control--grow {
  flex: 1;
  min-width: 0;
}

.admin-form-hint--inline {
  margin: -4px 0 0;
  font-size: 12px;
  line-height: 1.4;
}

/* 文档选择、问题输入、提问按钮统一 44px 行高 */
.admin-workspace__form :deep(.admin-control--grow .el-select__wrapper),
.admin-workspace__form :deep(.admin-control--grow .el-input__wrapper) {
  min-height: 44px;
  height: 44px;
  box-sizing: border-box;
  border-radius: 12px;
}

.admin-workspace__form :deep(.admin-control--grow .el-input__inner) {
  height: 42px;
  line-height: 42px;
}

.admin-workspace__form .admin-control--btn {
  flex-shrink: 0;
  min-width: 88px;
  height: 44px !important;
  margin: 0;
  padding: 0 20px;
  border-radius: 12px !important;
}

.admin-form-alert {
  margin: 0;
}

.admin-workspace__detail {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  overflow: hidden;
  padding-top: 2px;
}

.admin-workspace__detail > .el-empty {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 0;
}

.admin-detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-shrink: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--eq-text-secondary);
}

.admin-detail-q {
  margin: 0;
  font-size: 13px;
  font-weight: 600;
  color: var(--eq-text);
  flex-shrink: 0;
}

.answer-box--compact {
  flex-shrink: 0;
  padding: 12px 14px;
  margin-bottom: 0;
  font-size: 14px;
  line-height: 1.65;
  min-height: 48px;
  max-height: 120px;
  overflow-y: auto;
}

.admin-evidence-grid {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.admin-evidence-col {
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.admin-evidence-col .evidence-title {
  margin: 0 0 6px;
  font-size: 12px;
}

.admin-collapse {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  border: none;
}

@media (max-width: 960px) {
  .admin-evidence-grid {
    grid-template-columns: 1fr;
  }
}

.banner {
  margin-bottom: 0;
}

.section-card {
  margin-bottom: 0;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.meta-tags {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}

.meta-block {
  margin-bottom: 16px;
}

.answer-box {
  white-space: pre-wrap;
  line-height: 1.8;
  padding: 20px 22px;
  background: linear-gradient(180deg, #f8fafc 0%, #ffffff 100%);
  border: 1px solid var(--eq-border);
  border-radius: var(--eq-radius-md);
  color: var(--eq-text);
  margin-bottom: 16px;
  font-size: 15px;
  min-height: 64px;
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.8);
}

.evidence-title {
  font-weight: 500;
  margin: 8px 0;
}

.candidates-title {
  margin-top: 24px;
}

.chunk-meta {
  margin: 0 0 8px;
  color: #6b7280;
  font-size: 13px;
}

.hint {
  margin: 8px 0 0;
  color: #6b7280;
  font-size: 13px;
}

.error-text {
  color: #b42318;
}

.error-alert {
  margin-top: 16px;
}
</style>
