<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  feedbackCategoryLabel,
  feedbackStatusLabel,
  getMyFeedback,
  listMyFeedbacks,
  type FeedbackDetail,
  type FeedbackStatus,
  type FeedbackSummary,
} from '../api/feedback'

function feedbackStatusType(status: FeedbackStatus) {
  switch (status) {
    case 'PENDING':
      return 'warning'
    case 'IN_PROGRESS':
      return 'primary'
    case 'RESOLVED':
      return 'success'
    case 'CLOSED':
      return 'info'
    default:
      return 'info'
  }
}

const loading = ref(false)
const items = ref<FeedbackSummary[]>([])
const selected = ref<FeedbackDetail | null>(null)

async function refresh() {
  loading.value = true
  try {
    items.value = await listMyFeedbacks()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  } finally {
    loading.value = false
  }
}

async function openDetail(id: string) {
  loading.value = true
  try {
    selected.value = await getMyFeedback(id)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载详情失败')
  } finally {
    loading.value = false
  }
}

function formatTime(iso: string) {
  return new Date(iso).toLocaleString('zh-CN')
}

onMounted(() => {
  void refresh()
})
</script>

<template>
  <div class="page-stack page-stack--workspace" v-loading="loading">
    <div class="split-workspace">
      <el-card shadow="never" class="glass-panel split-workspace__panel">
        <template #header>
          <div class="card-header-row">
            <span>反馈列表</span>
            <el-button size="small" text type="primary" @click="refresh">刷新</el-button>
          </div>
        </template>
        <el-empty v-if="items.length === 0" description="暂无反馈">
            <p class="empty-hint">问答页有回答后可点「反馈本条」。</p>
          <RouterLink to="/qa">
            <el-button type="primary" size="small" round>去提问</el-button>
          </RouterLink>
        </el-empty>
        <div v-else class="split-workspace__scroll">
          <div
            v-for="item in items"
            :key="item.id"
            class="list-item"
            :class="{ active: selected?.id === item.id }"
            @click="openDetail(item.id)"
          >
            <div class="list-item__title">{{ feedbackCategoryLabel(item.category) }}</div>
            <div class="list-item__meta">
              <el-tag :type="feedbackStatusType(item.status)" size="small" effect="light" round>
                {{ feedbackStatusLabel(item.status) }}
              </el-tag>
              <span>{{ formatTime(item.createdAt) }}</span>
            </div>
          </div>
        </div>
      </el-card>

      <el-card shadow="never" class="glass-panel split-workspace__panel">
        <template v-if="selected" #header>
          <div class="detail-header">
            <span>反馈详情</span>
            <el-tag :type="feedbackStatusType(selected.status)" size="small" round>
              {{ feedbackStatusLabel(selected.status) }}
            </el-tag>
          </div>
        </template>
        <template v-else #header>
          <span>反馈详情</span>
        </template>

        <div v-if="selected" class="split-workspace__scroll detail-body">
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item label="分类">
              {{ feedbackCategoryLabel(selected.category) }}
            </el-descriptions-item>
            <el-descriptions-item label="我的说明">{{ selected.description || '—' }}</el-descriptions-item>
          </el-descriptions>

          <div
            v-if="selected.adminReply || selected.resolutionNote"
            class="admin-reply glass-panel"
          >
            <p class="admin-reply__title">管理员回复</p>
            <p v-if="selected.adminReply" class="admin-reply__body">{{ selected.adminReply }}</p>
            <p v-if="selected.resolutionNote" class="admin-reply__note">
              处理说明：{{ selected.resolutionNote }}
            </p>
            <p v-if="selected.handledBy" class="admin-reply__meta">处理人：{{ selected.handledBy }}</p>
          </div>
          <el-alert
            v-else-if="selected.status === 'PENDING' || selected.status === 'IN_PROGRESS'"
            type="info"
            :closable="false"
            show-icon
            class="pending-alert"
            title="管理员尚未回复，请耐心等待。"
          />

          <div class="section-title">关联问答</div>
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item label="问题">
              {{ selected.linkedMessage.question }}
            </el-descriptions-item>
            <el-descriptions-item label="回答">
              <span v-if="selected.linkedMessage.accessRestricted" class="restricted">
                {{ selected.linkedMessage.restrictionReason }}
              </span>
              <span v-else>{{ selected.linkedMessage.answer }}</span>
            </el-descriptions-item>
          </el-descriptions>
        </div>
        <el-empty v-else class="detail-empty" description="在左侧选择一条反馈查看详情" />
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.empty-hint {
  margin: 0 0 12px;
  max-width: 260px;
  font-size: 13px;
  line-height: 1.55;
  color: var(--eq-text-muted);
}

.list-item__meta {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.detail-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.detail-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.detail-empty {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}

.admin-reply {
  padding: 12px 14px;
  border-radius: var(--eq-radius-md);
  background: linear-gradient(135deg, rgba(16, 185, 129, 0.08), rgba(14, 165, 233, 0.06));
}

.admin-reply__title {
  margin: 0 0 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--eq-text);
}

.admin-reply__body {
  margin: 0 0 6px;
  font-size: 14px;
  line-height: 1.6;
  color: var(--eq-text);
  white-space: pre-wrap;
}

.admin-reply__note,
.admin-reply__meta {
  margin: 0;
  font-size: 13px;
  color: var(--eq-text-secondary);
  line-height: 1.5;
}

.admin-reply__meta {
  margin-top: 6px;
}

.pending-alert {
  margin: 0;
}

.section-title {
  font-weight: 600;
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--eq-text);
}

.restricted {
  color: #b45309;
}
</style>
