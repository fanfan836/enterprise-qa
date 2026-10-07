<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { listDocuments, type DocumentSummary } from '../api/documents'
import { askDocument, type AskResult } from '../api/qa'

const documents = ref<DocumentSummary[]>([])
const selectedId = ref('')
const question = ref('')
const asking = ref(false)
const result = ref<AskResult | null>(null)
const errorMessage = ref('')
const loadingList = ref(false)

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
  result.value = null
  errorMessage.value = ''
  try {
    result.value = await askDocument(selectedId.value, question.value.trim(), 5)
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '问答失败'
    ElMessage.error(errorMessage.value)
  } finally {
    asking.value = false
  }
}

watch(selectedId, () => {
  result.value = null
  errorMessage.value = ''
})

onMounted(() => {
  void refreshList()
})
</script>

<template>
  <div class="qa-page" v-loading="loadingList">
    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="banner"
      title="当前为单轮问答（非流式）。每次提问独立检索与生成，不保留多轮上下文。"
    />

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

    <el-card v-if="asking" shadow="never" class="section-card">
      <el-skeleton :rows="5" animated />
      <p class="hint">正在检索候选片段并调用本地模型生成回答，请勿重复提交…</p>
    </el-card>

    <el-card v-if="result && !asking" shadow="never" class="section-card">
      <template #header>
        <div class="card-header">
          <span>回答</span>
          <div class="meta-tags">
            <el-tag :type="result.grounded ? 'success' : 'warning'" size="small">
              {{ result.grounded ? '已生成' : '依据不足/拒答' }}
            </el-tag>
            <el-tag type="info" size="small">总耗时 {{ result.totalMs }} ms</el-tag>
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
      </el-descriptions>

      <div class="answer-box">{{ result.answer }}</div>

      <div class="evidence-title">回答引用来源</div>
      <p class="hint">仅展示回答正文中实际出现的引用编号所对应片段。</p>
      <el-empty
        v-if="result.evidences.length === 0"
        :description="result.grounded ? '回答未标注可映射的引用编号' : '依据不足，不展示无关片段作为回答依据'"
      />
      <el-collapse v-else>
        <el-collapse-item
          v-for="item in result.evidences"
          :key="`cited-${item.chunkId}`"
          :title="`[${item.citation}] 第 ${item.pageNumber} 页 · ${item.originalFilename}`"
        >
          <p class="chunk-meta">
            片段 #{{ item.chunkIndex }} · 距离 {{ Number(item.distance).toFixed(4) }} · {{ item.title }}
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
</template>

<style scoped>
.qa-page {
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
  line-height: 1.7;
  padding: 14px 16px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  color: #1f2a37;
  margin-bottom: 16px;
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
