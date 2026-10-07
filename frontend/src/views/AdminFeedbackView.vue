<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  feedbackCategoryLabel,
  feedbackStatusLabel,
  getAdminFeedback,
  listAdminFeedbacks,
  updateAdminFeedback,
  type FeedbackDetail,
  type FeedbackStatus,
  type FeedbackSummary,
} from '../api/feedback'

const loading = ref(false)
const items = ref<FeedbackSummary[]>([])
const selected = ref<FeedbackDetail | null>(null)
const adminReply = ref('')
const resolutionNote = ref('')
const nextStatus = ref<FeedbackStatus>('IN_PROGRESS')

async function refresh() {
  loading.value = true
  try {
    items.value = await listAdminFeedbacks()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  } finally {
    loading.value = false
  }
}

async function openDetail(id: string) {
  loading.value = true
  try {
    selected.value = await getAdminFeedback(id)
    adminReply.value = selected.value.adminReply ?? ''
    resolutionNote.value = selected.value.resolutionNote ?? ''
    nextStatus.value = selected.value.status
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载详情失败')
  } finally {
    loading.value = false
  }
}

async function submitUpdate() {
  if (!selected.value) return
  if (nextStatus.value === 'RESOLVED' && !resolutionNote.value.trim()) {
    ElMessage.warning('标记已解决须填写处理说明')
    return
  }
  loading.value = true
  try {
    selected.value = await updateAdminFeedback(selected.value.id, {
      status: nextStatus.value,
      adminReply: adminReply.value.trim(),
      resolutionNote: resolutionNote.value.trim(),
    })
    ElMessage.success('已保存')
    await refresh()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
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
      type="warning"
      :closable="false"
      show-icon
      class="banner"
      title="管理员反馈处理：可查看关联问答与来源；回复不修改制度原文，也不自动发布文档。"
    />

    <el-row :gutter="16">
      <el-col :span="9">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span>全部反馈</span>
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
            <div class="title">
              {{ item.username }} · {{ feedbackCategoryLabel(item.category) }}
            </div>
            <div class="meta">
              {{ feedbackStatusLabel(item.status) }} · {{ formatTime(item.updatedAt) }}
            </div>
          </div>
        </el-card>
      </el-col>

      <el-col :span="15">
        <el-card v-if="selected" shadow="never">
          <template #header>处理反馈</template>
          <el-descriptions :column="2" border size="small" class="meta-block">
            <el-descriptions-item label="提交人">{{ selected.username }}</el-descriptions-item>
            <el-descriptions-item label="分类">
              {{ feedbackCategoryLabel(selected.category) }}
            </el-descriptions-item>
            <el-descriptions-item label="员工说明" :span="2">
              {{ selected.description || '—' }}
            </el-descriptions-item>
          </el-descriptions>

          <div class="section-title">关联问答</div>
          <el-descriptions :column="1" border size="small" class="meta-block">
            <el-descriptions-item label="问题">
              {{ selected.linkedMessage.question }}
            </el-descriptions-item>
            <el-descriptions-item label="回答">
              {{ selected.linkedMessage.answer || '—' }}
            </el-descriptions-item>
          </el-descriptions>

          <el-alert
            v-if="selected.linkedMessage.accessRestricted"
            type="warning"
            :closable="false"
            show-icon
            class="warn-alert"
            :title="selected.linkedMessage.restrictionReason || '当前资料权限已变化'"
          />

          <div class="section-title">引用来源（归档快照）</div>
          <el-alert
            v-if="selected.linkedEvidences.accessRestricted && selected.linkedEvidences.restrictionReason"
            type="info"
            :closable="false"
            show-icon
            class="warn-alert"
            :title="selected.linkedEvidences.restrictionReason"
          />
          <el-collapse v-if="selected.linkedEvidences.evidences.length">
            <el-collapse-item
              v-for="ev in selected.linkedEvidences.evidences"
              :key="ev.chunkId"
              :title="`[${ev.citation}] 第 ${ev.pageNumber} 页`"
            >
              <el-input type="textarea" :rows="6" readonly :model-value="ev.text" />
            </el-collapse-item>
          </el-collapse>
          <el-empty v-else description="无引用" />

          <el-form label-position="top" class="form-block">
            <el-form-item label="状态">
              <el-select v-model="nextStatus" style="width: 100%">
                <el-option label="待处理" value="PENDING" />
                <el-option label="处理中" value="IN_PROGRESS" />
                <el-option label="已解决" value="RESOLVED" />
                <el-option label="已关闭" value="CLOSED" />
              </el-select>
            </el-form-item>
            <el-form-item label="管理员回复">
              <el-input v-model="adminReply" type="textarea" :rows="3" />
            </el-form-item>
            <el-form-item label="处理说明（已解决必填）">
              <el-input v-model="resolutionNote" type="textarea" :rows="3" />
            </el-form-item>
            <el-button type="primary" @click="submitUpdate">保存</el-button>
          </el-form>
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
.meta-block {
  margin-bottom: 8px;
}
.form-block {
  margin-top: 16px;
}
.warn-alert {
  margin: 12px 0;
}
.restricted {
  color: #b45309;
}
</style>
