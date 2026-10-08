<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import type { UploadProps, UploadRawFile } from 'element-plus'
import { ElMessage } from 'element-plus'
import {
  formatFileSize,
  getDocument,
  indexDocument,
  indexStatusLabel,
  indexStatusType,
  listChunks,
  listDocuments,
  parseStatusLabel,
  parseStatusType,
  publishDocument,
  publishStatusLabel,
  publishStatusType,
  searchVectors,
  unpublishDocument,
  updateIndexRange,
  uploadDocument,
  validatePdfFile,
  type ChunkSummary,
  type DocumentDetail,
  type DocumentSummary,
  type VectorSearchHit,
} from '../api/documents'
import { listKnowledgeBases, type KnowledgeBaseSummary } from '../api/knowledgeBases'
const documents = ref<DocumentSummary[]>([])
const knowledgeBases = ref<KnowledgeBaseSummary[]>([])
const selectedKnowledgeBaseId = ref('')
const selectedId = ref<string>('')
const selectedDocument = ref<DocumentDetail | null>(null)
const currentPage = ref(1)
const indexStartPage = ref<number | null>(null)
const indexEndPage = ref<number | null>(null)
const loadingList = ref(false)
const loadingDetail = ref(false)
const uploading = ref(false)
const savingRange = ref(false)
const indexing = ref(false)
const publishing = ref(false)
const chunks = ref<ChunkSummary[]>([])
const loadingChunks = ref(false)
const searchQuery = ref('')
const searching = ref(false)
const searchHits = ref<VectorSearchHit[]>([])

const currentPageContent = computed(() => {
  if (!selectedDocument.value) {
    return null
  }
  return selectedDocument.value.pages.find((page) => page.pageNumber === currentPage.value) ?? null
})

async function refreshList() {
  loadingList.value = true
  try {
    documents.value = await listDocuments()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载文档列表失败')
  } finally {
    loadingList.value = false
  }
}

async function refreshKnowledgeBases() {
  try {
    knowledgeBases.value = await listKnowledgeBases()
    const enabled = knowledgeBases.value.filter((kb) => kb.status === 'ENABLED')
    if (!selectedKnowledgeBaseId.value && enabled.length > 0) {
      selectedKnowledgeBaseId.value = enabled[0].id
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载知识库失败')
  }
}

async function loadDocument(id: string) {
  if (!id) {
    selectedDocument.value = null
    return
  }
  loadingDetail.value = true
  try {
    selectedDocument.value = await getDocument(id)
    currentPage.value = selectedDocument.value.totalPages > 0 ? 1 : 0
    indexStartPage.value = selectedDocument.value.indexStartPage
    indexEndPage.value = selectedDocument.value.indexEndPage
    if (selectedDocument.value.indexStatus === 'INDEXED') {
      await refreshChunks(id)
    } else {
      chunks.value = []
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载文档详情失败')
  } finally {
    loadingDetail.value = false
  }
}

watch(selectedId, (id) => {
  void loadDocument(id)
})

const beforeUpload: UploadProps['beforeUpload'] = (rawFile: UploadRawFile) => {
  const validationError = validatePdfFile(rawFile)
  if (validationError) {
    ElMessage.error(validationError)
    return false
  }
  return true
}

const customUpload: UploadProps['httpRequest'] = async (options) => {
  uploading.value = true
  try {
    if (!selectedKnowledgeBaseId.value) {
      ElMessage.warning('请先选择目标知识库')
      options.onError?.({ name: 'UploadError', message: '未选择知识库', status: 400, method: 'post', url: '/api/documents/upload' } as never)
      uploading.value = false
      return
    }
    const detail = await uploadDocument(options.file as File, selectedKnowledgeBaseId.value)
    ElMessage.success('上传完成')
    await refreshList()
    selectedId.value = detail.id
    selectedDocument.value = detail
    currentPage.value = detail.totalPages > 0 ? 1 : 0
    indexStartPage.value = detail.indexStartPage
    indexEndPage.value = detail.indexEndPage
    options.onSuccess?.(detail)
  } catch (error) {
    const message = error instanceof Error ? error.message : '上传失败'
    ElMessage.error(message)
    options.onError?.({ name: 'UploadError', message, status: 400, method: 'post', url: '/api/documents/upload' } as never)
  } finally {
    uploading.value = false
  }
}

async function refreshChunks(id: string) {
  loadingChunks.value = true
  try {
    chunks.value = await listChunks(id)
  } catch (error) {
    chunks.value = []
    ElMessage.error(error instanceof Error ? error.message : '加载分块失败')
  } finally {
    loadingChunks.value = false
  }
}

async function runIndex() {
  if (!selectedDocument.value) {
    return
  }
  indexing.value = true
  try {
    const result = await indexDocument(selectedDocument.value.id)
    ElMessage.success(result.skipped ? '相同范围与配置已索引，未重复写入' : `建立索引完成，共 ${result.chunkCount} 个片段`)
    selectedDocument.value = await getDocument(selectedDocument.value.id)
    await refreshList()
    await refreshChunks(selectedDocument.value.id)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '建立索引失败')
    if (selectedDocument.value) {
      selectedDocument.value = await getDocument(selectedDocument.value.id)
      await refreshList()
    }
  } finally {
    indexing.value = false
  }
}

async function runPublish() {
  if (!selectedDocument.value) return
  publishing.value = true
  try {
    selectedDocument.value = await publishDocument(selectedDocument.value.id)
    ElMessage.success('已确认发布，员工可在问答中使用')
    await refreshList()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '发布失败')
  } finally {
    publishing.value = false
  }
}

async function runUnpublish() {
  if (!selectedDocument.value) return
  publishing.value = true
  try {
    selectedDocument.value = await unpublishDocument(selectedDocument.value.id)
    ElMessage.success('已下架，不再参与问答与检索')
    await refreshList()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '下架失败')
  } finally {
    publishing.value = false
  }
}

async function runSearch() {
  if (!searchQuery.value.trim()) {
    ElMessage.warning('请输入检索问题')
    return
  }
  searching.value = true
  try {
    const result = await searchVectors(searchQuery.value.trim(), 5)
    searchHits.value = result.hits
    if (result.hits.length === 0) {
      ElMessage.info('未命中有效片段，请先建立索引')
    }
  } catch (error) {
    searchHits.value = []
    ElMessage.error(error instanceof Error ? error.message : '向量检索失败')
  } finally {
    searching.value = false
  }
}

async function saveIndexRange() {
  if (!selectedDocument.value || indexStartPage.value == null || indexEndPage.value == null) {
    ElMessage.warning('请先选择入库页码范围')
    return
  }
  savingRange.value = true
  try {
    selectedDocument.value = await updateIndexRange(
      selectedDocument.value.id,
      indexStartPage.value,
      indexEndPage.value,
    )
    ElMessage.success('入库页码范围已保存（尚未执行向量入库）')
    await refreshList()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存页码范围失败')
  } finally {
    savingRange.value = false
  }
}

onMounted(() => {
  void refreshKnowledgeBases()
  void refreshList()
})
</script>

<template>
  <div class="page-stack page-stack--workspace">
    <div class="documents-layout">
      <div class="documents-layout__left">
        <el-card shadow="never" class="glass-panel upload-card-compact upload-top-card">
          <template #header>
            <div class="card-header-row">
              <span>上传 PDF</span>
              <el-tag size="small" type="info" effect="plain">最大 20MB</el-tag>
            </div>
          </template>

          <el-form-item label="知识库" class="kb-field kb-field--compact">
            <el-select
              v-model="selectedKnowledgeBaseId"
              placeholder="请选择"
              size="small"
              style="width: 100%"
              :disabled="uploading || knowledgeBases.length === 0"
            >
              <el-option
                v-for="kb in knowledgeBases.filter((k) => k.status === 'ENABLED')"
                :key="kb.id"
                :label="kb.name"
                :value="kb.id"
              />
            </el-select>
          </el-form-item>

          <el-upload
            drag
            accept=".pdf,application/pdf"
            :show-file-list="false"
            :before-upload="beforeUpload"
            :http-request="customUpload"
            :disabled="uploading"
          >
            <div class="upload-inner">
              <p class="upload-title">拖拽或点击选择 PDF</p>
            </div>
          </el-upload>
        </el-card>

        <el-card
          shadow="never"
          class="glass-panel fill-panel fill-panel--table"
          v-loading="loadingList"
        >
          <template #header>已上传文档</template>
          <el-empty v-if="documents.length === 0" description="暂无文档" />
          <div v-else class="doc-table-host">
          <el-table
            :data="documents"
            highlight-current-row
            style="width: 100%"
            @row-click="(row: DocumentSummary) => (selectedId = row.id)"
          >
            <el-table-column prop="originalFilename" label="文件名" min-width="140" show-overflow-tooltip />
            <el-table-column label="状态" width="110">
              <template #default="{ row }">
                <el-tag :type="parseStatusType(row.parseStatus)" size="small">
                  {{ parseStatusLabel(row.parseStatus) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="页数" width="70" prop="totalPages" />
            <el-table-column label="入库" width="90">
              <template #default="{ row }">
                <el-tag :type="indexStatusType(row.indexStatus)" size="small">
                  {{ indexStatusLabel(row.indexStatus) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="发布" width="90">
              <template #default="{ row }">
                <el-tag :type="publishStatusType(row.publishStatus)" size="small">
                  {{ publishStatusLabel(row.publishStatus) }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
          </div>
        </el-card>
      </div>

      <el-card
        shadow="never"
        class="glass-panel fill-panel documents-preview-panel"
        v-loading="loadingDetail"
      >
          <template #header>正文预览</template>

          <el-empty v-if="!selectedDocument" description="请选择左侧文档查看预览" />

          <template v-else>
            <el-descriptions :column="2" border size="small" class="meta-block">
              <el-descriptions-item label="原始文件名">{{ selectedDocument.originalFilename }}</el-descriptions-item>
              <el-descriptions-item label="文件大小">{{ formatFileSize(selectedDocument.fileSizeBytes) }}</el-descriptions-item>
              <el-descriptions-item label="总页数">{{ selectedDocument.totalPages || '—' }}</el-descriptions-item>
              <el-descriptions-item label="解析状态">
                <el-tag :type="parseStatusType(selectedDocument.parseStatus)" size="small">
                  {{ parseStatusLabel(selectedDocument.parseStatus) }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="文件哈希" :span="2">
                <span class="mono">{{ selectedDocument.fileHash }}</span>
              </el-descriptions-item>
              <el-descriptions-item label="解析说明" :span="2">
                {{ selectedDocument.parseMessage }}
              </el-descriptions-item>
            </el-descriptions>

            <el-alert
              v-if="selectedDocument.parseStatus !== 'PARSED'"
              type="warning"
              :closable="false"
              show-icon
              class="alert-block"
              :title="selectedDocument.parseMessage"
            />

            <template v-if="selectedDocument.totalPages > 0">
              <div class="preview-toolbar">
                <span>查看页码（保留 PDF 原始页码）</span>
                <el-select v-model="currentPage" style="width: 120px">
                  <el-option
                    v-for="page in selectedDocument.totalPages"
                    :key="page"
                    :label="`第 ${page} 页`"
                    :value="page"
                  />
                </el-select>
              </div>

              <el-input
                type="textarea"
                :rows="14"
                readonly
                :model-value="
                  currentPageContent?.hasText
                    ? currentPageContent.text
                    : '（本页未提取到可检索文字，可能是空白页、扫描页或图片内容）'
                "
              />

              <div class="range-block">
                <div class="range-title">入库页码范围与向量入库</div>
                <div class="range-inputs">
                  <el-input-number v-model="indexStartPage" :min="1" :max="selectedDocument.totalPages" />
                  <span>至</span>
                  <el-input-number v-model="indexEndPage" :min="1" :max="selectedDocument.totalPages" />
                  <el-button
                    type="primary"
                    plain
                    :loading="savingRange"
                    :disabled="selectedDocument.parseStatus !== 'PARSED'"
                    @click="saveIndexRange"
                  >
                    保存范围
                  </el-button>
                  <el-button
                    type="success"
                    :loading="indexing"
                    :disabled="selectedDocument.parseStatus !== 'PARSED' || indexing"
                    @click="runIndex"
                  >
                    建立索引
                  </el-button>
                </div>
                <el-descriptions :column="2" border size="small" class="index-meta">
                  <el-descriptions-item label="索引状态">
                    <el-tag :type="indexStatusType(selectedDocument.indexStatus)" size="small">
                      {{ indexStatusLabel(selectedDocument.indexStatus) }}
                    </el-tag>
                  </el-descriptions-item>
                  <el-descriptions-item label="片段数量">{{ selectedDocument.chunkCount || 0 }}</el-descriptions-item>
                  <el-descriptions-item label="嵌入模型">{{ selectedDocument.embeddingModel || '—' }}</el-descriptions-item>
                  <el-descriptions-item label="向量维数">{{ selectedDocument.embeddingDimensions ?? '—' }}</el-descriptions-item>
                  <el-descriptions-item label="索引说明" :span="2">
                    {{ selectedDocument.indexMessage || '尚未建立索引' }}
                  </el-descriptions-item>
                  <el-descriptions-item label="发布状态">
                    <el-tag :type="publishStatusType(selectedDocument.publishStatus)" size="small">
                      {{ publishStatusLabel(selectedDocument.publishStatus) }}
                    </el-tag>
                  </el-descriptions-item>
                  <el-descriptions-item label="发布时间">
                    {{ selectedDocument.publishedAt || '—' }}
                  </el-descriptions-item>
                </el-descriptions>
                <div class="range-inputs" style="margin-top: 12px">
                  <el-button
                    type="primary"
                    :loading="publishing"
                    :disabled="
                      publishing ||
                      selectedDocument.indexStatus !== 'INDEXED' ||
                      selectedDocument.chunkCount <= 0 ||
                      selectedDocument.publishStatus === 'PUBLISHED'
                    "
                    @click="runPublish"
                  >
                    确认发布
                  </el-button>
                  <el-button
                    type="warning"
                    plain
                    :loading="publishing"
                    :disabled="publishing || selectedDocument.publishStatus !== 'PUBLISHED'"
                    @click="runUnpublish"
                  >
                    下架
                  </el-button>
                </div>
                <p class="hint">
                  草稿不参与问答；索引成功后须确认发布。修改页码范围会回到草稿并需重新索引与发布。
                </p>
              </div>

              <div class="range-block">
                <div class="range-title">向量检索验证（本轮不生成回答）</div>
                <div class="range-inputs">
                  <el-input
                    v-model="searchQuery"
                    placeholder="例如：出差报销需要哪些材料"
                    style="max-width: 420px"
                    @keyup.enter="runSearch"
                  />
                  <el-button type="primary" :loading="searching" @click="runSearch">检索</el-button>
                </div>
                <el-table v-if="searchHits.length" :data="searchHits" style="width: 100%; margin-top: 12px" size="small">
                  <el-table-column prop="pageNumber" label="页码" width="70" />
                  <el-table-column prop="chunkIndex" label="片段#" width="70" />
                  <el-table-column prop="distance" label="距离" width="90">
                    <template #default="{ row }">{{ Number(row.distance).toFixed(4) }}</template>
                  </el-table-column>
                  <el-table-column prop="title" label="标题" min-width="160" show-overflow-tooltip />
                  <el-table-column prop="text" label="正文摘录" min-width="240" show-overflow-tooltip />
                </el-table>
              </div>

              <el-card v-if="selectedDocument.indexStatus === 'INDEXED'" shadow="never" class="chunks-card" v-loading="loadingChunks">
                <template #header>分块预览（{{ chunks.length }}）</template>
                <el-empty v-if="chunks.length === 0" description="暂无分块" />
                <el-collapse v-else>
                  <el-collapse-item
                    v-for="chunk in chunks"
                    :key="chunk.id"
                    :title="`#${chunk.chunkIndex} · 第 ${chunk.pageNumber} 页 · ${chunk.title}`"
                  >
                    <p class="chunk-meta">
                      向量：{{ chunk.hasEmbedding ? `${chunk.embeddingDimensions} 维` : '无' }}
                    </p>
                    <el-input type="textarea" :rows="6" readonly :model-value="chunk.text" />
                  </el-collapse-item>
                </el-collapse>
              </el-card>
            </template>
          </template>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.section-card {
  margin-bottom: 0;
}

.upload-top-card {
  flex-shrink: 0;
}

.upload-top-card :deep(.el-card__header) {
  padding: 10px 14px;
}

.upload-top-card :deep(.el-card__body) {
  overflow: visible;
  padding: 10px 14px 12px;
}

.kb-field--compact {
  margin-bottom: 8px;
}

.kb-field--compact :deep(.el-form-item__label) {
  font-size: 12px;
  padding-bottom: 4px;
}

.upload-card-compact :deep(.el-upload) {
  width: 100%;
}

.upload-card-compact :deep(.el-upload-dragger) {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: 52px;
  padding: 10px 12px;
  box-sizing: border-box;
}

.kb-field {
  margin-bottom: 10px;
}

.upload-inner {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  text-align: center;
  pointer-events: none;
}

.upload-title {
  margin: 0;
  font-size: 14px;
  font-weight: 400;
  color: var(--eq-upload-hint, var(--eq-text-muted));
  line-height: 1.5;
}

.upload-hint {
  margin: 0;
  color: var(--eq-text-muted);
  font-size: 13px;
  line-height: 1.6;
}

.meta-block,
.alert-block,
.preview-toolbar,
.range-block {
  margin-top: 16px;
}

.preview-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.range-title {
  margin-bottom: 8px;
  font-weight: 500;
}

.range-inputs {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
  word-break: break-all;
}

.index-meta {
  margin-top: 12px;
}

.chunks-card {
  margin-top: 16px;
}

.chunk-meta {
  margin: 0 0 8px;
  color: var(--eq-text-muted);
  font-size: 13px;
}

.hint {
  margin: 8px 0 0;
  color: var(--eq-text-muted);
  font-size: 13px;
}
</style>
