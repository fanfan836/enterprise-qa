<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { fetchBackendHealth, type HealthResponse } from '../api/health'

type ConnectionState = 'checking' | 'connected' | 'disconnected'

const connectionState = ref<ConnectionState>('checking')
const health = ref<HealthResponse | null>(null)
const errorMessage = ref('')
const lastCheckedAt = ref('')

const modules = [
  { name: '智能问答', desc: '多轮 + 流式 RAG，证据可追溯', link: '/qa', tone: 'sky' },
  { name: '文档入库', desc: '上传 · 解析 · 索引 · 发布', link: '/documents', tone: 'violet' },
  { name: '知识库', desc: '启停与员工授权', link: '/knowledge-bases', tone: 'emerald' },
  { name: '我的反馈', desc: '提交与查看处理进度', link: '/feedback', tone: 'amber' },
  { name: '反馈处理', desc: '管理员回复闭环', link: '/admin/feedback', tone: 'rose' },
  { name: '效果评估', desc: '封存测试集批量跑分', link: '/admin/eval', tone: 'indigo' },
]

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
  timer = window.setInterval(() => void checkHealth(), 15000)
})

onUnmounted(() => {
  if (timer !== undefined) window.clearInterval(timer)
})
</script>

<template>
  <div class="home">
    <section class="hero glass-panel">
      <div class="hero-text">
        <p class="eyebrow">Enterprise Knowledge QA</p>
        <h2>把制度文档变成可对话的知识</h2>
        <p class="lead">
          真实 PDF 入库、混合检索、本地大模型生成。每一次回答都有证据支撑，每一次追问都记得上下文。
        </p>
      </div>
      <div class="status-pill" :class="connectionState">
        <span class="status-dot" />
        <span v-if="connectionState === 'checking'">检测连接…</span>
        <span v-else-if="connectionState === 'connected'">服务正常</span>
        <span v-else>未连接</span>
        <el-button
          size="small"
          round
          plain
          :loading="connectionState === 'checking'"
          @click="checkHealth"
        >
          刷新
        </el-button>
      </div>
    </section>

    <section class="stats-row">
      <div class="stat-card glass-panel">
        <span class="stat-label">后端</span>
        <strong>{{ health?.status || '—' }}</strong>
      </div>
      <div class="stat-card glass-panel">
        <span class="stat-label">服务</span>
        <strong>{{ health?.service || '—' }}</strong>
      </div>
      <div class="stat-card glass-panel">
        <span class="stat-label">最近检测</span>
        <strong class="stat-sm">{{ lastCheckedAt || '—' }}</strong>
      </div>
    </section>

    <p v-if="errorMessage" class="error-banner">{{ errorMessage }}</p>

    <section class="module-grid">
      <router-link
        v-for="mod in modules"
        :key="mod.link"
        :to="mod.link"
        class="module-card"
        :class="`module-card--${mod.tone}`"
      >
        <div class="module-icon">{{ mod.name.slice(0, 1) }}</div>
        <div>
          <h3>{{ mod.name }}</h3>
          <p>{{ mod.desc }}</p>
        </div>
        <span class="module-arrow">→</span>
      </router-link>
    </section>
  </div>
</template>

<style scoped>
.home {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.hero {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 24px;
  padding: 28px 32px;
  border-radius: var(--eq-radius-lg);
}

.eyebrow {
  margin: 0 0 8px;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: var(--eq-primary-dark);
}

.hero h2 {
  margin: 0 0 12px;
  font-size: 26px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--eq-text);
}

.lead {
  margin: 0;
  max-width: 560px;
  font-size: 15px;
  line-height: 1.7;
  color: var(--eq-text-secondary);
}

.status-pill {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 16px;
  border-radius: var(--eq-radius-full);
  background: rgba(255, 255, 255, 0.8);
  border: 1px solid var(--eq-border);
  font-size: 13px;
  font-weight: 500;
  white-space: nowrap;
}

.status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #94a3b8;
}

.status-pill.connected .status-dot {
  background: var(--eq-success);
  box-shadow: 0 0 0 4px rgba(16, 185, 129, 0.2);
}

.status-pill.disconnected .status-dot {
  background: #ef4444;
}

.stats-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
}

.stat-card {
  padding: 18px 20px;
  border-radius: var(--eq-radius-md);
}

.stat-label {
  display: block;
  font-size: 12px;
  color: var(--eq-text-muted);
  margin-bottom: 6px;
}

.stat-card strong {
  font-size: 18px;
  color: var(--eq-text);
}

.stat-sm {
  font-size: 13px !important;
  font-weight: 500 !important;
}

.error-banner {
  margin: 0;
  padding: 12px 16px;
  border-radius: var(--eq-radius-sm);
  background: #fef2f2;
  color: #b91c1c;
  font-size: 14px;
}

.module-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 16px;
}

.module-card {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  padding: 22px 20px;
  border-radius: var(--eq-radius-md);
  background: var(--eq-surface-solid);
  border: 1px solid var(--eq-border);
  box-shadow: var(--eq-shadow-sm);
  transition: all var(--eq-transition);
  position: relative;
  overflow: hidden;
}

.module-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 3px;
  opacity: 0;
  transition: opacity var(--eq-transition);
}

.module-card--sky::before { background: linear-gradient(90deg, #0ea5e9, #38bdf8); }
.module-card--violet::before { background: linear-gradient(90deg, #8b5cf6, #a78bfa); }
.module-card--emerald::before { background: linear-gradient(90deg, #10b981, #34d399); }
.module-card--amber::before { background: linear-gradient(90deg, #f59e0b, #fbbf24); }
.module-card--rose::before { background: linear-gradient(90deg, #f43f5e, #fb7185); }
.module-card--indigo::before { background: linear-gradient(90deg, #6366f1, #818cf8); }

.module-card:hover {
  transform: translateY(-3px);
  box-shadow: var(--eq-shadow-md);
  border-color: rgba(14, 165, 233, 0.25);
}

.module-card:hover::before {
  opacity: 1;
}

.module-icon {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: var(--eq-primary-soft);
  color: var(--eq-primary-dark);
  font-weight: 700;
  font-size: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.module-card h3 {
  margin: 0 0 4px;
  font-size: 16px;
  font-weight: 650;
  color: var(--eq-text);
}

.module-card p {
  margin: 0;
  font-size: 13px;
  color: var(--eq-text-secondary);
  line-height: 1.5;
}

.module-arrow {
  margin-left: auto;
  align-self: center;
  color: var(--eq-text-muted);
  font-size: 18px;
  transition: transform var(--eq-transition);
}

.module-card:hover .module-arrow {
  transform: translateX(4px);
  color: var(--eq-primary);
}

@media (max-width: 768px) {
  .hero {
    flex-direction: column;
  }

  .stats-row {
    grid-template-columns: 1fr;
  }
}
</style>
