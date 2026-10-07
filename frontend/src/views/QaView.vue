<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { listDocuments, type DocumentSummary } from '../api/documents'
import { askDocumentStream, type AskEvidence, type AskResult } from '../api/qa'
import { createFeedback, type FeedbackCategory } from '../api/feedback'
import {
  getQaMessage,
  getQaMessageEvidences,
  getQaSession,
  listQaSessions,
  type QaMessageDetail,
  type QaSessionDetail,
  type QaSessionSummary,
} from '../api/qaHistory'

const documents = ref<DocumentSummary[]>([])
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
const historyMessage = ref<QaMessageDetail | null>(null)
const historyEvidences = ref<AskEvidence[]>([])
const historyCandidates = ref<AskEvidence[]>([])
const historyAccessRestricted = ref(false)
const historyRestrictionReason = ref('')
const loadingHistoryDetail = ref(false)
const feedbackDialogVisible = ref(false)
const feedbackCategory = ref<FeedbackCategory>('WRONG_ANSWER')
const feedbackDescription = ref('')
const submittingFeedback = ref(false)

const indexedDocuments = computed(() =>
  documents.value.filter(
    (doc) =>
      doc.indexStatus === 'INDEXED' &&
      doc.chunkCount > 0 &&
      doc.publishStatus === 'PUBLISHED',
  ),
)

const selectedDocument = computed(
  () => documents.value.find((doc) => doc.id === selectedId.value) ?? null,
)

const indexRangeText = computed(() => {
  const doc = selectedDocument.value
  if (!doc || doc.indexStartPage == null || doc.indexEndPage == null) {
    return '—'
  }
  return `第 ${doc.indexStartPage}–${doc.indexEndPage} 页`
})

function formatTime(iso: string) {
  return new Date(iso).toLocaleString('zh-CN')
}

async function refreshList() {
  loadingList.value = true
  errorMessage.value = ''
  try {
    documents.value = await listDocuments()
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

function startNewSession() {
  currentSessionId.value = null
  selectedHistorySession.value = null
  historyMessage.value = null
  historyEvidences.value = []
  historyCandidates.value = []
  result.value = null
  question.value = ''
}

async function refreshSessionSidebar(sessionId: string, clearMainPanel = true) {
  loadingHistoryDetail.value = true
  try {
    const detail = await getQaSession(sessionId)
    selectedHistorySession.value = detail
    currentSessionId.value = sessionId
    selectedId.value = detail.documentId
    if (clearMainPanel) {
      historyMessage.value = null
      historyEvidences.value = []
      historyCandidates.value = []
      result.value = null
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载会话失败')
  } finally {
    loadingHistoryDetail.value = false
  }
}

async function loadSessionHistory(sessionId: string) {
  await refreshSessionSidebar(sessionId, true)
}

async function loadHistoryMessage(sessionId: string, messageId: string) {
  loadingHistoryDetail.value = true
  try {
    const [message, evidences] = await Promise.all([
      getQaMessage(sessionId, messageId),
      getQaMessageEvidences(sessionId, messageId),
    ])
    historyMessage.value = message
    historyAccessRestricted.value = evidences.accessRestricted
    historyRestrictionReason.value = evidences.restrictionReason ?? ''
    historyEvidences.value = evidences.evidences
    historyCandidates.value = evidences.candidates
    result.value = null
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载历史消息失败')
  } finally {
    loadingHistoryDetail.value = false
  }
}

async function submitQuestion() {
  if (asking.value) {
    return
  }
  if (!selectedId.value) {
    ElMessage.warning('请先选择已建立索引的文档')
    return
  }
  if (!question.value.trim()) {
    ElMessage.warning('请输入问题')
    return
  }
  asking.value = true
  const q = question.value.trim()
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
  historyMessage.value = null
  errorMessage.value = ''
  try {
    result.value = await askDocumentStream(
      selectedId.value,
      q,
      5,
      currentSessionId.value,
      (delta) => {
        if (result.value) {
          result.value = { ...result.value, answer: result.value.answer + delta }
        }
      },
    )
    if (result.value.sessionId) {
      currentSessionId.value = result.value.sessionId
    }
    await refreshSessions()
    if (currentSessionId.value) {
      await refreshSessionSidebar(currentSessionId.value, false)
    }
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '问答失败'
    ElMessage.error(errorMessage.value)
  } finally {
    asking.value = false
  }
}

watch(selectedId, (newId, oldId) => {
  if (oldId && newId !== oldId && currentSessionId.value) {
    startNewSession()
  } else {
    result.value = null
    errorMessage.value = ''
  }
})

function feedbackTarget() {
  if (historyMessage.value && selectedHistorySession.value) {
    return {
      sessionId: selectedHistorySession.value.id,
      messageId: historyMessage.value.id,
    }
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
  <div class="qa-page" v-loading="loadingList">
    <div class="feature-strip glass-panel">
      <span class="strip-item">多轮上下文</span>
      <span class="strip-dot">·</span>
      <span class="strip-item">流式生成</span>
      <span class="strip-dot">·</span>
      <span class="strip-item">混合检索</span>
      <span class="strip-dot">·</span>
      <span class="strip-item muted">切换文档将新建会话</span>
    </div>

    <div class="qa-layout">
      <el-card shadow="never" class="history-card" v-loading="loadingSessions">
        <template #header>
          <div class="card-header">
            <span>我的问答历史</span>
            <el-button size="small" @click="refreshSessions">刷新</el-button>
          </div>
        </template>

        <el-button size="small" type="primary" plain class="new-session-btn" @click="startNewSession">
          新会话
        </el-button>
        <p v-if="currentSessionId" class="hint">当前会话 ID：{{ currentSessionId.slice(0, 8) }}…</p>

        <el-empty v-if="sessions.length === 0" description="暂无历史记录" />
        <el-scrollbar v-else max-height="420px">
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
        </el-scrollbar>

        <div v-if="selectedHistorySession" class="session-messages">
          <div class="evidence-title">会话消息</div>
          <el-empty v-if="selectedHistorySession.messages.length === 0" description="会话暂无消息" />
          <div
            v-for="msg in selectedHistorySession.messages"
            :key="msg.id"
            class="message-item"
            @click="loadHistoryMessage(selectedHistorySession.id, msg.id)"
          >
            <div class="message-q">{{ msg.question }}</div>
            <div v-if="msg.accessRestricted" class="message-a restricted">
              {{ msg.restrictionReason || '内容暂不可展示' }}
            </div>
            <div v-else class="message-a">{{ msg.answerPreview || '—' }}</div>
          </div>
        </div>
      </el-card>

      <div class="qa-main">
        <el-card shadow="never" class="section-card">
          <template #header>
            <div class="card-header">
              <span>智能问答</span>
              <el-tag type="info">仅依据所选文档的当前有效索引</el-tag>
            </div>
          </template>

          <el-form label-position="top" @submit.prevent>
            <el-form-item label="已索引文档">
              <el-select
                v-model="selectedId"
                placeholder="请选择已索引文档"
                style="width: 100%"
                :disabled="asking"
              >
                <el-option
                  v-for="doc in indexedDocuments"
                  :key="doc.id"
                  :label="`${doc.originalFilename}（片段 ${doc.chunkCount} · 页 ${doc.indexStartPage}-${doc.indexEndPage}）`"
                  :value="doc.id"
                />
              </el-select>
              <p class="hint">当前索引页码范围：{{ indexRangeText }}</p>
              <p v-if="indexedDocuments.length === 0" class="hint error-text">
                暂无已索引文档。请先到「文档上传」页上传并建立索引。
              </p>
            </el-form-item>

            <el-form-item label="问题">
              <el-input
                v-model="question"
                type="textarea"
                :rows="3"
                placeholder="例如：员工出差回来后，应在多少个工作日内办理报销？"
                :disabled="asking || indexedDocuments.length === 0"
                @keydown.meta.enter="submitQuestion"
                @keydown.ctrl.enter="submitQuestion"
              />
            </el-form-item>

            <el-button
              type="primary"
              :loading="asking"
              :disabled="asking || !selectedId || !question.trim()"
              @click="submitQuestion"
            >
              {{ asking ? '生成中…' : '提问' }}
            </el-button>
          </el-form>

          <el-alert
            v-if="errorMessage"
            class="error-alert"
            type="danger"
            :closable="false"
            show-icon
            :title="errorMessage"
          />
        </el-card>

        <el-card
          v-if="historyMessage && !asking && !result"
          shadow="never"
          class="section-card"
          v-loading="loadingHistoryDetail"
        >
          <template #header>
            <div class="card-header">
              <span>历史记录</span>
              <div class="meta-tags">
                <el-tag type="info" size="small">{{ formatTime(historyMessage.createdAt) }}</el-tag>
                <el-button
                  v-if="!historyMessage.accessRestricted"
                  size="small"
                  @click="feedbackDialogVisible = true"
                >
                  提交反馈
                </el-button>
              </div>
            </div>
          </template>

          <el-descriptions :column="2" border size="small" class="meta-block">
            <el-descriptions-item label="问题" :span="2">
              {{ historyMessage.question }}
            </el-descriptions-item>
            <el-descriptions-item label="资料">{{ historyMessage.originalFilename }}</el-descriptions-item>
            <el-descriptions-item label="状态">{{ historyMessage.status }}</el-descriptions-item>
          </el-descriptions>

          <el-alert
            v-if="historyMessage.accessRestricted"
            type="warning"
            :closable="false"
            show-icon
            :title="historyMessage.restrictionReason || '当前无权查看历史内容'"
            class="error-alert"
          />

          <template v-else>
            <div class="answer-box">{{ historyMessage.answer }}</div>

            <div class="evidence-title">回答引用来源（复核授权后）</div>
            <el-empty v-if="historyEvidences.length === 0" description="无可用引用或依据不足" />
            <el-collapse v-else>
              <el-collapse-item
                v-for="item in historyEvidences"
                :key="`hist-cited-${item.chunkId}`"
                :title="`[${item.citation}] 第 ${item.pageNumber} 页 · ${item.originalFilename}`"
              >
                <el-input type="textarea" :rows="8" readonly :model-value="item.text" />
              </el-collapse-item>
            </el-collapse>

            <div class="evidence-title candidates-title">检索候选片段</div>
            <el-empty v-if="historyCandidates.length === 0" description="无检索候选" />
            <el-collapse v-else>
              <el-collapse-item
                v-for="item in historyCandidates"
                :key="`hist-cand-${item.chunkId}`"
                :title="`候选 [${item.citation}] 第 ${item.pageNumber} 页`"
              >
                <el-input type="textarea" :rows="6" readonly :model-value="item.text" />
              </el-collapse-item>
            </el-collapse>
          </template>
        </el-card>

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

        <el-card v-if="result" shadow="never" class="section-card">
          <template #header>
            <div class="card-header">
              <span>回答</span>
              <div class="meta-tags">
                <el-tag v-if="asking" type="primary" size="small">生成中…</el-tag>
                <el-tag v-else :type="result.grounded ? 'success' : 'warning'" size="small">
                  {{ result.grounded ? '已生成' : '依据不足/拒答' }}
                </el-tag>
                <el-tag v-if="!asking" type="info" size="small">总耗时 {{ result.totalMs }} ms</el-tag>
                <el-button
                  v-if="result.sessionId && result.messageId"
                  size="small"
                  @click="feedbackDialogVisible = true"
                >
                  提交反馈
                </el-button>
              </div>
            </div>
          </template>

          <el-descriptions :column="2" border size="small" class="meta-block">
            <el-descriptions-item label="问题" :span="2">{{ result.question }}</el-descriptions-item>
            <el-descriptions-item label="索引页码范围">
              第 {{ result.indexStartPage ?? '—' }}–{{ result.indexEndPage ?? '—' }} 页
            </el-descriptions-item>
            <el-descriptions-item label="状态码">{{ result.status }}</el-descriptions-item>
            <el-descriptions-item label="生成模型">{{ result.chatModel }}</el-descriptions-item>
            <el-descriptions-item label="嵌入模型">{{ result.embeddingModel }}</el-descriptions-item>
            <el-descriptions-item label="检索耗时">{{ result.retrievalMs }} ms</el-descriptions-item>
            <el-descriptions-item label="生成耗时">{{ result.generationMs }} ms</el-descriptions-item>
            <el-descriptions-item label="检索候选数">{{ result.candidateCount }}</el-descriptions-item>
            <el-descriptions-item label="回答引用数">{{ result.citedCount }}</el-descriptions-item>
            <el-descriptions-item v-if="result.contextTurnCount > 0" label="多轮上下文" :span="2">
              已带入最近 {{ result.contextTurnCount }} 轮对话
            </el-descriptions-item>
          </el-descriptions>

          <div class="answer-box" :class="{ 'streaming-cursor': asking && result.answer }">
            {{ result.answer || (asking ? '正在思考…' : '') }}
          </div>

          <div class="evidence-title">回答引用来源</div>
          <p class="hint">仅展示回答正文中实际出现的引用编号所对应片段。</p>
          <el-empty
            v-if="result.evidences.length === 0"
            :description="
              result.grounded ? '回答未标注可映射的引用编号' : '依据不足，不展示无关片段作为回答依据'
            "
          />
          <el-collapse v-else>
            <el-collapse-item
              v-for="item in result.evidences"
              :key="`cited-${item.chunkId}`"
              :title="`[${item.citation}] 第 ${item.pageNumber} 页 · ${item.originalFilename}`"
            >
              <p class="chunk-meta">
                片段 #{{ item.chunkIndex }} · 距离 {{ Number(item.distance).toFixed(4) }} ·
                {{ item.title }}
              </p>
              <el-input type="textarea" :rows="10" readonly :model-value="item.text" />
            </el-collapse-item>
          </el-collapse>

          <div class="evidence-title candidates-title">检索候选片段</div>
          <p class="hint">以下为送入模型前的检索结果，用于诊断；不等于回答依据。</p>
          <el-empty v-if="result.candidates.length === 0" description="无检索候选" />
          <el-collapse v-else>
            <el-collapse-item
              v-for="item in result.candidates"
              :key="`cand-${item.chunkId}`"
              :title="`候选 [${item.citation}] 第 ${item.pageNumber} 页 · 距离 ${Number(item.distance).toFixed(4)}`"
            >
              <p class="chunk-meta">
                片段 #{{ item.chunkIndex }} · {{ item.originalFilename }} · {{ item.title }}
              </p>
              <el-input type="textarea" :rows="10" readonly :model-value="item.text" />
            </el-collapse-item>
          </el-collapse>
        </el-card>
      </div>
    </div>
  </div>
</template>

<style scoped>
.qa-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.feature-strip {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 12px 18px;
  border-radius: var(--eq-radius-full);
  font-size: 13px;
}

.strip-item {
  color: var(--eq-text-secondary);
  font-weight: 500;
}

.strip-item.muted {
  color: var(--eq-text-muted);
}

.strip-dot {
  color: var(--eq-text-muted);
}

.qa-layout {
  display: grid;
  grid-template-columns: 300px 1fr;
  gap: 18px;
  align-items: start;
}

@media (max-width: 960px) {
  .qa-layout {
    grid-template-columns: 1fr;
  }
}

.history-card {
  margin-bottom: 0;
}

.new-session-btn {
  margin-bottom: 8px;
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

.session-messages {
  margin-top: 16px;
  border-top: 1px solid #e5e7eb;
  padding-top: 12px;
}

.message-item {
  padding: 8px 10px;
  border-radius: 6px;
  margin-bottom: 6px;
  cursor: pointer;
  background: #f9fafb;
}

.message-item:hover {
  background: #eef2ff;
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
