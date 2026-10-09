<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  getSealedTestSet,
  runSealedEval,
  type EvalBatchResult,
  type EvalTestSetInfo,
  type RetrievalMode,
} from '../api/eval'

const loading = ref(false)
const running = ref(false)
const testSet = ref<EvalTestSetInfo | null>(null)
const result = ref<EvalBatchResult | null>(null)
const selectedSet = ref('dev-v1')
const humanReview = ref<Record<string, string>>({})

const retrievalMode = ref<RetrievalMode>('hybrid')

async function loadTestSet() {
  loading.value = true
  testSet.value = null
  result.value = null
  humanReview.value = {}
  try {
    testSet.value = await getSealedTestSet(selectedSet.value)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载测试集失败')
  } finally {
    loading.value = false
  }
}

async function runEval() {
  running.value = true
  result.value = null
  humanReview.value = {}
  try {
    ElMessage.info('评测运行中，完成后请逐题对照标准答案复核。')
    result.value = await runSealedEval(retrievalMode.value, 5, selectedSet.value)
    humanReview.value = Object.fromEntries(result.value.results.map(row => [row.caseId, "pending"]))
    ElMessage.success('评估完成')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '评估失败')
  } finally {
    running.value = false
  }
}

function exportResult() {
  if (!result.value) return
  const data = { ...result.value, humanReview: humanReview.value }
  const url = URL.createObjectURL(new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' }))
  const link = document.createElement('a')
  link.href = url
  link.download = `eval-${result.value.testSetVersion}-${result.value.retrievalMode}-${Date.now()}.json`
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

function pagesLabel(pages: number[]) {
  return pages.length ? pages.join('、') : '无可回答证据页'
}

onMounted(() => {
  void loadTestSet()
})
</script>

<template>
  <div class="page-stack page-stack--workspace" v-loading="loading">
    <div class="eval-layout">
      <div class="eval-layout__left">
        <el-card shadow="never" class="glass-panel fill-panel eval-cases-card">
          <template #header>
            <el-select v-model="selectedSet" :disabled="running || loading" @change="loadTestSet" style="width: 100%">
              <el-option label="开发集 · 20 题" value="dev-v1" />
              <el-option label="旧集 · 10 题（已使用）" value="sealed-v1" />
            </el-select>
          </template>
          <template v-if="testSet">
            <p class="eval-meta">{{ testSet.version }} · {{ testSet.caseCount }} 题</p>
            <p class="eval-meta">{{ testSet.description }}</p>
            <el-table :data="testSet.cases" size="small" style="width: 100%">
              <el-table-column type="expand">
                <template #default="{ row }">
                  <div class="case-detail">
                    <p>文档：{{ row.originalFilename || row.documentId }}</p>
                    <p>证据 PDF 页码：{{ pagesLabel(row.evidencePages) }}</p>
                    <p>标准答案：{{ row.standardAnswer || '旧集未标注' }}</p>
                    <p v-if="row.sourceExcerpt">原文：{{ row.sourceExcerpt }}</p>
                    <p v-if="row.reviewNotes">复核要点：{{ row.reviewNotes }}</p>
                  </div>
                </template>
              </el-table-column>
              <el-table-column prop="id" label="ID" width="70" />
              <el-table-column prop="category" label="类型" width="140" />
              <el-table-column prop="question" label="问题" />
            </el-table>
          </template>
        </el-card>

        <div class="eval-toolbar glass-panel">
          <div class="eval-toolbar__mode">
            <span class="eval-toolbar__label">检索</span>
            <el-select v-model="retrievalMode" :disabled="running" size="default" style="width: 140px">
              <el-option label="hybrid" value="hybrid" />
              <el-option label="vector" value="vector" />
              <el-option label="bm25" value="bm25" />
            </el-select>
          </div>
          <div class="eval-toolbar__actions">
            <el-button type="primary" :loading="running" :disabled="loading || !testSet" @click="runEval">运行</el-button>
            <el-button :disabled="running || loading" @click="loadTestSet">刷新</el-button>
            <el-button :disabled="running || !result" @click="exportResult">导出结果</el-button>
          </div>
        </div>
      </div>

      <el-card shadow="never" class="glass-panel fill-panel eval-result-card">
        <template #header>运行与人工复核</template>
        <p class="eval-meta">关键词和状态一致仅作辅助，证据页覆盖不代表条款引用正确。请核对主体、条件、例外及结论后标注。</p>
        <div class="eval-result-body">
          <template v-if="result">
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="模式">{{ result.retrievalMode }}</el-descriptions-item>
              <el-descriptions-item label="题数">{{ result.totalCases }}</el-descriptions-item>
              <el-descriptions-item label="依据状态一致">
                {{ result.groundedMatchCount }} / {{ result.totalCases }}
              </el-descriptions-item>
              <el-descriptions-item label="拒答状态一致">
                {{ result.refusalMatchCount }} / {{ result.totalCases }}
              </el-descriptions-item>
              <el-descriptions-item label="关键词辅助通过">
                {{ result.keywordPassCount }} / {{ result.totalCases }}
              </el-descriptions-item>
              <el-descriptions-item label="检索证据页覆盖">
                {{ result.avgEvidencePageCoverage === null ? '未标注' : `${Math.round(result.avgEvidencePageCoverage * 100)}%` }}
              </el-descriptions-item>
              <el-descriptions-item label="均耗时">
                {{ Math.round(result.avgTotalMs) }} ms
              </el-descriptions-item>
            </el-descriptions>

            <el-table :data="result.results" size="small" class="result-table">
              <el-table-column type="expand">
                <template #default="{ row }">
                  <div class="case-detail">
                    <p>问题：{{ row.question }}</p>
                    <p>完整回答：{{ row.answer }}</p>
                    <p>标准答案：{{ row.standardAnswer || '旧集未标注' }}</p>
                    <p>标准证据页：{{ pagesLabel(row.evidencePages) }}</p>
                    <p>检索页：{{ row.retrievedPages.join('、') || '无' }}；引用页：{{ row.citedPages.join('、') || '无' }}</p>
                    <p v-if="row.sourceExcerpt">原文：{{ row.sourceExcerpt }}</p>
                    <p v-if="row.reviewNotes">复核要点：{{ row.reviewNotes }}</p>
                  </div>
                </template>
              </el-table-column>
              <el-table-column prop="caseId" label="ID" width="60" />
              <el-table-column label="指标" width="160">
                <template #default="{ row }">
                  <el-tag :type="row.groundedMatch ? 'success' : 'danger'" size="small">G</el-tag>
                  <el-tag :type="row.refusalMatch ? 'success' : 'danger'" size="small">R</el-tag>
                  <el-tag :type="row.keywordPass ? 'success' : 'warning'" size="small">K</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="人工复核" width="125">
                <template #default="{ row }">
                  <el-select v-model="humanReview[row.caseId]" placeholder="待复核" size="small">
                    <el-option label="待复核" value="pending" />
                    <el-option label="正确" value="correct" />
                    <el-option label="部分正确" value="partial" />
                    <el-option label="错误" value="incorrect" />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column prop="totalMs" label="ms" width="72" />
              <el-table-column prop="answerPreview" label="摘要" show-overflow-tooltip />
            </el-table>
          </template>
          <el-empty v-else description="运行评估后在此查看结果" />
        </div>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.case-detail {
  padding: 0 16px;
  line-height: 1.7;
  white-space: pre-wrap;
}

.eval-layout__left {
  min-height: 0;
  height: 100%;
  display: grid;
  grid-template-rows: minmax(0, 1fr) auto;
  gap: var(--eq-section-gap, 24px);
}

.eval-cases-card {
  min-height: 0;
}

.eval-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding: 12px 16px;
  border-radius: var(--eq-radius-lg);
}

.eval-toolbar__mode {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.eval-toolbar__label {
  font-size: 13px;
  font-weight: 500;
  color: var(--eq-text-secondary);
  flex-shrink: 0;
}

.eval-toolbar__actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.eval-result-card {
  min-height: 0;
}

.eval-result-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 100%;
}

.eval-meta {
  margin: 0 0 10px;
  font-size: 13px;
  color: var(--eq-text-secondary);
}

.result-table {
  margin-top: 4px;
}
</style>
