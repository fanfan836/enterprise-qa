<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  feedbackCategoryLabel,
  feedbackStatusLabel,
  getMyFeedback,
  listMyFeedbacks,
  type FeedbackDetail,
  type FeedbackSummary,
} from '../api/feedback'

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
  <div v-loading="loading">
    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="banner"
      title="查看您提交的问答反馈及管理员处理结果。"
    />

    <el-row :gutter="16">
      <el-col :span="10">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span>我的反馈</span>
              <el-button size="small" @click="refresh">刷新</el-button>
            </div>
          </template>
          <el-empty v-if="items.length === 0" description="暂无反馈" />
          <div
            v-for="item in items"
            :key="item.id"
            class="item"
            :class="{ active: selected?.id === item.id }"
            @click="openDetail(item.id)"
          >
            <div class="title">{{ feedbackCategoryLabel(item.category) }}</div>
            <div class="meta">
              {{ feedbackStatusLabel(item.status) }} · {{ formatTime(item.createdAt) }}
            </div>
          </div>
        </el-card>
      </el-col>

      <el-col :span="14">
        <el-card v-if="selected" shadow="never">
          <template #header>反馈详情</template>
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item label="分类">
              {{ feedbackCategoryLabel(selected.category) }}
            </el-descriptions-item>
            <el-descriptions-item label="状态">
              {{ feedbackStatusLabel(selected.status) }}
            </el-descriptions-item>
            <el-descriptions-item label="说明">{{ selected.description || '—' }}</el-descriptions-item>
            <el-descriptions-item label="管理员回复">
              {{ selected.adminReply || '—' }}
            </el-descriptions-item>
            <el-descriptions-item label="处理说明">
              {{ selected.resolutionNote || '—' }}
            </el-descriptions-item>
            <el-descriptions-item label="处理人">
              {{ selected.handledBy || '—' }}
            </el-descriptions-item>
          </el-descriptions>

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
        </el-card>
        <el-empty v-else description="请选择一条反馈" />
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.banner {
  margin-bottom: 16px;
}
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.item {
  padding: 10px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  margin-bottom: 8px;
  cursor: pointer;
}
.item.active,
.item:hover {
  border-color: #409eff;
  background: #f0f7ff;
}
.title {
  font-weight: 500;
}
.meta {
  font-size: 12px;
  color: #6b7280;
  margin-top: 4px;
}
.section-title {
  font-weight: 500;
  margin: 16px 0 8px;
}
.restricted {
  color: #b45309;
}
</style>
