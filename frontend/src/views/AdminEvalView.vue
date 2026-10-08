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
  <div class="page-stack page-stack--workspace" v-loading="loading">
    <div class="eval-layout">
      <div class="eval-layout__left">
        <el-card shadow="never" class="glass-panel fill-panel eval-cases-card">
          <template #header>测试集</template>
          <template v-if="testSet">
            <p class="eval-meta">v{{ testSet.version }} · {{ testSet.caseCount }} 题</p>
            <el-table :data="testSet.cases" size="small" style="width: 100%">
              <el-table-column prop="id" label="ID" width="70" />
              <el-table-column prop="category" label="类型" width="140" />
              <el-table-column prop="question" label="问题" />
            </el-table>
          </template>
        </el-card>

        <div class="eval-toolbar glass-panel">
          <div class="eval-toolbar__mode">
            <span class="eval-toolbar__label">检索</span>
            <el-select v-model="retrievalMode" size="default" style="width: 140px">
              <el-option label="hybrid" value="hybrid" />
              <el-option label="vector" value="vector" />
              <el-option label="bm25" value="bm25" />
            </el-select>
          </div>
          <div class="eval-toolbar__actions">
            <el-button type="primary" :loading="running" @click="runEval">运行</el-button>
            <el-button :disabled="running" @click="loadTestSet">刷新</el-button>
          </div>
        </div>
      </div>

      <el-card shadow="never" class="glass-panel fill-panel eval-result-card">
        <template #header>运行与结果</template>
        <div class="eval-result-body">
          <template v-if="result">
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="模式">{{ result.retrievalMode }}</el-descriptions-item>
              <el-descriptions-item label="题数">{{ result.totalCases }}</el-descriptions-item>
              <el-descriptions-item label="G 一致">
                {{ result.groundedMatchCount }} / {{ result.totalCases }}
              </el-descriptions-item>
              <el-descriptions-item label="R 一致">
                {{ result.refusalMatchCount }} / {{ result.totalCases }}
              </el-descriptions-item>
              <el-descriptions-item label="K 通过">
                {{ result.keywordPassCount }} / {{ result.totalCases }}
              </el-descriptions-item>
              <el-descriptions-item label="均耗时">
                {{ Math.round(result.avgTotalMs) }} ms
              </el-descriptions-item>
            </el-descriptions>

            <el-table :data="result.results" size="small" class="result-table">
              <el-table-column prop="caseId" label="ID" width="60" />
              <el-table-column label="指标" width="160">
                <template #default="{ row }">
                  <el-tag :type="row.groundedMatch ? 'success' : 'danger'" size="small">G</el-tag>
                  <el-tag :type="row.refusalMatch ? 'success' : 'danger'" size="small">R</el-tag>
                  <el-tag :type="row.keywordPass ? 'success' : 'warning'" size="small">K</el-tag>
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
