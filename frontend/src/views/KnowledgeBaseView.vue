<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  createKnowledgeBase,
  knowledgeBaseStatusLabel,
  listKnowledgeBaseGrants,
  listKnowledgeBases,
  updateKnowledgeBase,
  updateKnowledgeBaseGrants,
  type KnowledgeBaseStatus,
  type KnowledgeBaseSummary,
} from '../api/knowledgeBases'

const loading = ref(false)
const items = ref<KnowledgeBaseSummary[]>([])
const dialogVisible = ref(false)
const grantDialogVisible = ref(false)
const saving = ref(false)
const savingGrants = ref(false)
const editingId = ref<string | null>(null)
const grantKbId = ref('')
const grantUsernames = ref<string[]>([])

const form = ref({
  name: '',
  description: '',
  status: 'ENABLED' as KnowledgeBaseStatus,
})

async function refresh() {
  loading.value = true
  try {
    items.value = await listKnowledgeBases()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载知识库失败')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  form.value = { name: '', description: '', status: 'ENABLED' }
  dialogVisible.value = true
}

function openEdit(row: KnowledgeBaseSummary) {
  editingId.value = row.id
  form.value = { name: row.name, description: row.description, status: row.status }
  dialogVisible.value = true
}

async function save() {
  if (!form.value.name.trim()) {
    ElMessage.warning('请输入知识库名称')
    return
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateKnowledgeBase(editingId.value, form.value)
      ElMessage.success('已更新')
    } else {
      await createKnowledgeBase(form.value)
      ElMessage.success('已创建')
    }
    dialogVisible.value = false
    await refresh()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    saving.value = false
  }
}

async function openGrants(row: KnowledgeBaseSummary) {
  grantKbId.value = row.id
  try {
    grantUsernames.value = await listKnowledgeBaseGrants(row.id)
    grantDialogVisible.value = true
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载授权失败')
  }
}

async function saveGrants() {
  savingGrants.value = true
  try {
    await updateKnowledgeBaseGrants(grantKbId.value, grantUsernames.value)
    ElMessage.success('授权已更新')
    grantDialogVisible.value = false
    await refresh()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存授权失败')
  } finally {
    savingGrants.value = false
  }
}

onMounted(() => {
  void refresh()
})
</script>

<template>
  <div class="kb-page" v-loading="loading">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>知识库管理</span>
          <el-button type="primary" @click="openCreate">新建知识库</el-button>
        </div>
      </template>

      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="员工仅能访问已授权且启用的知识库内资料；停用或撤权后立即生效。"
        class="hint"
      />

      <el-table :data="items" stripe style="width: 100%; margin-top: 16px">
        <el-table-column prop="name" label="名称" min-width="160" />
        <el-table-column prop="description" label="说明" min-width="200" show-overflow-tooltip />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">
              {{ knowledgeBaseStatusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="grantCount" label="授权员工数" width="110" />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="openGrants(row)">授权</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑知识库' : '新建知识库'" width="480px">
      <el-form label-position="top">
        <el-form-item label="名称">
          <el-input v-model="form.name" maxlength="80" show-word-limit />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="form.description" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="grantDialogVisible" title="员工授权" width="480px">
      <p class="hint-text">输入员工用户名（如 employee），可多选。仅员工账号有效。</p>
      <el-select
        v-model="grantUsernames"
        multiple
        filterable
        allow-create
        default-first-option
        placeholder="输入用户名后回车"
        style="width: 100%"
      />
      <template #footer>
        <el-button @click="grantDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingGrants" @click="saveGrants">保存授权</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.kb-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.hint {
  margin-bottom: 0;
}

.hint-text {
  margin: 0 0 12px;
  color: #6b7280;
  font-size: 13px;
}
</style>
