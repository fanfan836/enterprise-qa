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
const retrievalMode = ref<RetrievalMode>('hybrid')

async function loadTestSet() {
  loading.value = true
  try {
    testSet.value = await getSealedTestSet()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载测试集失败')
  } finally {
    loading.value = false
  }
}

async function runEval() {
  running.value = true
  result.value = null
  try {
    ElMessage.info('正在运行封存测试集（约 5–15 分钟，取决于 Ollama）…')
    result.value = await runSealedEval(retrievalMode.value, 5)
    ElMessage.success('评估完成')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '评估失败')
  } finally {
    running.value = false
  }
}

onMounted(() => {
  void loadTestSet()
})
</script>

<template>
  <div v-loading="loading">
    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="banner"
      title="封存测试集批量评估：调用真实 Ollama 生成，耗时较长。结果含自动指标，人工 0/1/2 分需另录。"
    />

    <el-card shadow="never" class="section">
      <template #header>测试集</template>
      <template v-if="testSet">
        <p>版本：{{ testSet.version }} · 文档 ID：{{ testSet.documentId.slice(0, 8) }}… · {{ testSet.caseCount }} 题</p>
        <el-table :data="testSet.cases" size="small" max-height="280">
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="category" label="类型" width="140" />
          <el-table-column prop="question" label="问题" />
        </el-table>
      </template>
    </el-card>

    <el-card shadow="never" class="section">
      <template #header>运行评估</template>
      <el-form inline>
        <el-form-item label="检索模式">
          <el-select v-model="retrievalMode" style="width: 140px">
            <el-option label="hybrid" value="hybrid" />
            <el-option label="vector" value="vector" />
            <el-option label="bm25" value="bm25" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="running" @click="runEval">运行 10 题</el-button>
          <el-button @click="loadTestSet">刷新测试集</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card v-if="result" shadow="never" class="section">
      <template #header>结果摘要</template>
      <el-descriptions :column="2" border size="small">
        <el-descriptions-item label="检索模式">{{ result.retrievalMode }}</el-descriptions-item>
        <el-descriptions-item label="总题数">{{ result.totalCases }}</el-descriptions-item>
        <el-descriptions-item label="grounded 一致">
          {{ result.groundedMatchCount }} / {{ result.totalCases }}
        </el-descriptions-item>
        <el-descriptions-item label="拒答一致">
          {{ result.refusalMatchCount }} / {{ result.totalCases }}
        </el-descriptions-item>
        <el-descriptions-item label="关键词通过">
          {{ result.keywordPassCount }} / {{ result.totalCases }}
        </el-descriptions-item>
        <el-descriptions-item label="平均总耗时">
          {{ Math.round(result.avgTotalMs) }} ms
        </el-descriptions-item>
      </el-descriptions>

      <el-table :data="result.results" size="small" class="result-table">
        <el-table-column prop="caseId" label="ID" width="60" />
        <el-table-column label="指标" width="200">
          <template #default="{ row }">
            <el-tag :type="row.groundedMatch ? 'success' : 'danger'" size="small">G</el-tag>
            <el-tag :type="row.refusalMatch ? 'success' : 'danger'" size="small">R</el-tag>
            <el-tag :type="row.keywordPass ? 'success' : 'warning'" size="small">K</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="totalMs" label="耗时 ms" width="90" />
        <el-table-column prop="answerPreview" label="回答摘要" show-overflow-tooltip />
      </el-table>
      <p class="hint">G=grounded 一致 · R=拒答一致 · K=关键词通过</p>
    </el-card>
  </div>
</template>

<style scoped>
.banner {
  margin-bottom: 16px;
}
.section {
  margin-bottom: 16px;
}
.result-table {
  margin-top: 16px;
}
.hint {
  margin-top: 8px;
  color: #6b7280;
  font-size: 13px;
}
</style>
