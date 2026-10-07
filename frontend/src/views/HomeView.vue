<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { fetchBackendHealth, type HealthResponse } from '../api/health'

type ConnectionState = 'checking' | 'connected' | 'disconnected'

const connectionState = ref<ConnectionState>('checking')
const health = ref<HealthResponse | null>(null)
const errorMessage = ref('')
const lastCheckedAt = ref('')

let timer: number | undefined

async function checkHealth() {
  connectionState.value = 'checking'
  errorMessage.value = ''
  try {
    const data = await fetchBackendHealth()
    health.value = data
    connectionState.value = data.status === 'UP' ? 'connected' : 'disconnected'
    if (data.status !== 'UP') {
      errorMessage.value = `后端状态为 ${data.status}`
    }
  } catch (error) {
    health.value = null
    connectionState.value = 'disconnected'
    errorMessage.value = error instanceof Error ? error.message : '无法连接后端'
  } finally {
    lastCheckedAt.value = new Date().toLocaleString('zh-CN')
  }
}

onMounted(() => {
  void checkHealth()
  timer = window.setInterval(() => {
    void checkHealth()
  }, 15000)
})

onUnmounted(() => {
  if (timer !== undefined) {
    window.clearInterval(timer)
  }
})
</script>

<template>
  <el-card class="status-card" shadow="never">
    <template #header>
      <div class="card-header">
        <span>后端连接状态</span>
        <el-button size="small" :loading="connectionState === 'checking'" @click="checkHealth">
          重新检测
        </el-button>
      </div>
    </template>

    <el-descriptions :column="1" border>
      <el-descriptions-item label="连接结果">
        <el-tag v-if="connectionState === 'checking'" type="info">检测中</el-tag>
        <el-tag v-else-if="connectionState === 'connected'" type="success">已连接</el-tag>
        <el-tag v-else type="danger">未连接</el-tag>
      </el-descriptions-item>
      <el-descriptions-item label="接口">GET /api/health（经 Vite 代理至 127.0.0.1:8080）</el-descriptions-item>
      <el-descriptions-item label="服务标识">{{ health?.service || '—' }}</el-descriptions-item>
      <el-descriptions-item label="后端状态">{{ health?.status || '—' }}</el-descriptions-item>
      <el-descriptions-item label="后端时间戳">{{ health?.timestamp || '—' }}</el-descriptions-item>
      <el-descriptions-item label="最近检测">{{ lastCheckedAt || '—' }}</el-descriptions-item>
      <el-descriptions-item v-if="errorMessage" label="错误信息">
        <span class="error-text">{{ errorMessage }}</span>
      </el-descriptions-item>
    </el-descriptions>
  </el-card>

  <el-card class="modules-card" shadow="never">
    <template #header>功能模块</template>
    <el-table
      :data="[
        { name: '智能问答（多轮 + 流式 RAG）', status: '已可用', link: '/qa' },
        { name: '文档上传 / 索引 / 发布', status: '已可用', link: '/documents' },
        { name: '知识库与员工授权', status: '已可用', link: '/knowledge-bases' },
        { name: '登录与两角色鉴权', status: '已可用', link: '/login' },
        { name: '问答反馈闭环', status: '已可用', link: '/feedback' },
        { name: '封存测试集评估', status: '已可用', link: '/admin/eval' },
      ]"
      style="width: 100%"
    >
      <el-table-column prop="name" label="模块" />
      <el-table-column prop="status" label="状态" width="140">
        <template #default="{ row }">
          <router-link v-if="row.link" :to="row.link">
            <el-tag type="success">{{ row.status }}</el-tag>
          </router-link>
          <el-tag v-else type="warning">{{ row.status }}</el-tag>
        </template>
      </el-table-column>
    </el-table>
    <p class="hint">未实现功能不提供模拟答案或统计数据。</p>
  </el-card>
</template>

<style scoped>
.status-card,
.modules-card {
  margin-bottom: 20px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.error-text {
  color: #b42318;
}

.hint {
  margin: 16px 0 0;
  color: #6b7280;
  font-size: 13px;
}
</style>
