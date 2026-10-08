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
/** 关联问答 / 引用默认折叠，保证处理表单一屏可见 */
const detailSections = ref<string[]>([])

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
    detailSections.value = []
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
  <div class="page-stack page-stack--workspace" v-loading="loading">
    <div class="split-workspace">
      <el-card shadow="never" class="glass-panel split-workspace__panel">
        <template #header>
          <div class="card-header-row">
            <span>全部反馈</span>
            <el-button size="small" text type="primary" @click="refresh">刷新</el-button>
          </div>
        </template>
        <el-empty v-if="items.length === 0" description="暂无反馈" />
        <div v-else class="split-workspace__scroll">
          <div
            v-for="item in items"
            :key="item.id"
            class="list-item"
            :class="{ active: selected?.id === item.id }"
            @click="openDetail(item.id)"
          >
            <div class="list-item__title">
              {{ item.username }} · {{ feedbackCategoryLabel(item.category) }}
            </div>
            <div class="list-item__meta">
              {{ feedbackStatusLabel(item.status) }} · {{ formatTime(item.updatedAt) }}
            </div>
          </div>
        </div>
      </el-card>

      <el-card shadow="never" class="glass-panel split-workspace__panel split-workspace__panel--detail">
        <template #header>
          <span>处理反馈</span>
        </template>

        <div v-if="selected" class="admin-detail-fit">
          <el-descriptions :column="2" border size="small" class="meta-block meta-block--compact">
            <el-descriptions-item label="提交人">{{ selected.username }}</el-descriptions-item>
            <el-descriptions-item label="分类">
              {{ feedbackCategoryLabel(selected.category) }}
            </el-descriptions-item>
            <el-descriptions-item label="员工说明" :span="2">
              <span class="meta-ellipsis">{{ selected.description || '—' }}</span>
            </el-descriptions-item>
          </el-descriptions>

          <el-collapse v-model="detailSections" class="detail-sections">
            <el-collapse-item name="qa" title="关联问答">
              <el-descriptions :column="1" border size="small" class="compact-desc">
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
            </el-collapse-item>

            <el-collapse-item
              name="evidence"
              :title="`引用来源（归档）${selected.linkedEvidences.evidences.length ? ` · ${selected.linkedEvidences.evidences.length} 条` : ' · 无'}`"
            >
              <el-alert
                v-if="selected.linkedEvidences.accessRestricted && selected.linkedEvidences.restrictionReason"
                type="info"
                :closable="false"
                show-icon
                class="warn-alert"
                :title="selected.linkedEvidences.restrictionReason"
              />
              <el-collapse v-if="selected.linkedEvidences.evidences.length" class="evidence-collapse">
                <el-collapse-item
                  v-for="ev in selected.linkedEvidences.evidences"
                  :key="ev.chunkId"
                  :title="`[${ev.citation}] 第 ${ev.pageNumber} 页`"
                >
                  <el-input type="textarea" :rows="3" readonly :model-value="ev.text" />
                </el-collapse-item>
              </el-collapse>
              <p v-else class="evidence-empty">无引用</p>
            </el-collapse-item>
          </el-collapse>

          <el-form label-position="top" class="form-block" @submit.prevent>
            <div class="form-block__row">
              <el-form-item label="状态" class="form-block__status">
                <el-select v-model="nextStatus" style="width: 100%">
                  <el-option label="待处理" value="PENDING" />
                  <el-option label="处理中" value="IN_PROGRESS" />
                  <el-option label="已解决" value="RESOLVED" />
                  <el-option label="已关闭" value="CLOSED" />
                </el-select>
              </el-form-item>
            </div>
            <div class="form-block__grid">
              <el-form-item label="管理员回复">
                <el-input v-model="adminReply" type="textarea" :rows="2" resize="none" />
              </el-form-item>
              <el-form-item label="处理说明（已解决必填）">
                <el-input v-model="resolutionNote" type="textarea" :rows="2" resize="none" />
              </el-form-item>
            </div>
            <el-button type="primary" @click="submitUpdate">保存</el-button>
          </el-form>
        </div>
        <el-empty v-else class="detail-empty" description="请选择一条反馈" />
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.meta-block {
  margin-bottom: 0;
  flex-shrink: 0;
}

.meta-block--compact :deep(.el-descriptions__cell) {
  padding: 6px 10px !important;
}

.meta-ellipsis {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  line-height: 1.45;
}

.compact-desc :deep(.el-descriptions__body) {
  font-size: 13px;
}

.admin-detail-fit {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  overflow: hidden;
}

.detail-sections {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  border: none;
  --el-collapse-header-height: 40px;
}

.detail-sections :deep(.el-collapse-item__header) {
  font-weight: 600;
  font-size: 13px;
}

.form-block {
  flex-shrink: 0;
  padding-top: 4px;
  border-top: 1px solid var(--eq-border);
}

.form-block :deep(.el-form-item) {
  margin-bottom: 8px;
}

.form-block__row {
  max-width: 220px;
}

.form-block__grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

@media (max-width: 1100px) {
  .form-block__grid {
    grid-template-columns: 1fr;
  }
}

.warn-alert {
  margin: 8px 0 0;
}

.evidence-collapse {
  border: none;
}

.evidence-empty {
  margin: 0;
  font-size: 13px;
  color: var(--eq-text-muted);
}

.detail-empty {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}
</style>
