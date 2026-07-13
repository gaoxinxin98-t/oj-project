<template>
  <div class="ai-knowledge-page">
    <section class="knowledge-section">
      <div class="section-title">知识导入</div>
      <el-form :model="importForm" label-width="86px">
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="文档ID">
              <el-input v-model="importForm.docId" clearable placeholder="可空，后端自动生成" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="标题">
              <el-input v-model="importForm.title" clearable placeholder="如：动态规划基础" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="类型">
              <el-select v-model="importForm.docType" clearable placeholder="选择类型">
                <el-option label="算法知识" value="algorithm" />
                <el-option label="平台说明" value="platform" />
                <el-option label="题解资料" value="solution" />
                <el-option label="手动资料" value="manual" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="来源">
          <el-input v-model="importForm.sourceRef" clearable placeholder="题目ID、文件名或链接" />
        </el-form-item>
        <el-form-item label="内容">
          <el-input
            v-model="importForm.content"
            type="textarea"
            :rows="9"
            maxlength="100000"
            show-word-limit
            placeholder="粘贴要写入 Redis Stack 向量库的知识文本"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="importing" @click="onImport">导入向量库</el-button>
          <el-button plain @click="resetImport">清空</el-button>
        </el-form-item>
      </el-form>

      <el-table v-if="importResult.documentIds.length" :data="importRows" height="220px">
        <el-table-column prop="documentId" label="分片ID" min-width="260" show-overflow-tooltip />
        <el-table-column prop="docId" label="文档ID" width="220" show-overflow-tooltip />
      </el-table>
    </section>

    <section class="knowledge-section">
      <div class="section-title">检索验证</div>
      <el-form :model="searchForm" inline>
        <el-form-item label="问题">
          <el-input v-model="searchForm.query" clearable placeholder="输入要检索的知识问题" style="width: 420px" />
        </el-form-item>
        <el-form-item label="TopK">
          <el-input-number v-model="searchForm.topK" :min="1" :max="20" />
        </el-form-item>
        <el-form-item label="阈值">
          <el-input-number v-model="searchForm.similarityThreshold" :min="0" :max="1" :step="0.05" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" plain :loading="searching" @click="onSearch">检索</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="searching" :data="searchResults" height="320px">
        <el-table-column prop="id" label="分片ID" min-width="220" show-overflow-tooltip />
        <el-table-column prop="score" label="相似度" width="100">
          <template #default="{ row }">{{ formatScore(row.score) }}</template>
        </el-table-column>
        <el-table-column label="来源" width="220" show-overflow-tooltip>
          <template #default="{ row }">{{ row.metadata?.title || row.metadata?.source_ref || '-' }}</template>
        </el-table-column>
        <el-table-column prop="text" label="内容" min-width="420" show-overflow-tooltip />
      </el-table>
    </section>

    <section class="knowledge-section">
      <div class="section-title">删除分片</div>
      <el-form :model="deleteForm">
        <el-form-item label="分片ID" label-width="86px">
          <el-input
            v-model="deleteForm.documentIdsText"
            type="textarea"
            :rows="3"
            placeholder="每行一个分片ID，可从导入结果或检索结果复制"
          />
        </el-form-item>
        <el-form-item label-width="86px">
          <el-button type="danger" plain :loading="deleting" @click="onDelete">删除</el-button>
        </el-form-item>
      </el-form>
    </section>
  </div>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import {
  deleteAiKnowledgeService,
  importAiKnowledgeService,
  searchAiKnowledgeService,
} from '@/apis/ai'

const importForm = reactive({
  docId: '',
  title: '',
  docType: 'manual',
  sourceRef: '',
  content: '',
})

const searchForm = reactive({
  query: '',
  topK: 3,
  similarityThreshold: 0.65,
})

const deleteForm = reactive({
  documentIdsText: '',
})

const importing = ref(false)
const searching = ref(false)
const deleting = ref(false)
const importResult = reactive({
  docId: '',
  documentIds: [],
})
const searchResults = ref([])

const importRows = computed(() =>
  importResult.documentIds.map(documentId => ({
    docId: importResult.docId,
    documentId,
  }))
)

async function onImport() {
  if (!importForm.title || !importForm.content) {
    ElMessage.warning('请填写标题和内容')
    return
  }
  importing.value = true
  try {
    const result = await importAiKnowledgeService({
      docId: importForm.docId || null,
      title: importForm.title,
      docType: importForm.docType || 'manual',
      sourceRef: importForm.sourceRef || null,
      content: importForm.content,
    })
    importResult.docId = result.data?.docId || ''
    importResult.documentIds = result.data?.documentIds || []
    deleteForm.documentIdsText = importResult.documentIds.join('\n')
    ElMessage.success(`已导入 ${result.data?.chunkCount || 0} 个分片`)
  } finally {
    importing.value = false
  }
}

function resetImport() {
  importForm.docId = ''
  importForm.title = ''
  importForm.docType = 'manual'
  importForm.sourceRef = ''
  importForm.content = ''
  importResult.docId = ''
  importResult.documentIds = []
}

async function onSearch() {
  if (!searchForm.query) {
    ElMessage.warning('请输入检索问题')
    return
  }
  searching.value = true
  try {
    const result = await searchAiKnowledgeService({
      query: searchForm.query,
      topK: searchForm.topK,
      similarityThreshold: searchForm.similarityThreshold,
    })
    searchResults.value = result.data?.results || []
  } finally {
    searching.value = false
  }
}

async function onDelete() {
  const documentIds = deleteForm.documentIdsText
    .split(/\r?\n/)
    .map(item => item.trim())
    .filter(Boolean)
  if (!documentIds.length) {
    ElMessage.warning('请输入要删除的分片ID')
    return
  }
  await ElMessageBox.confirm('确认删除这些向量分片？', '温馨提示', {
    confirmButtonText: '确认',
    cancelButtonText: '取消',
    type: 'warning',
  })
  deleting.value = true
  try {
    const result = await deleteAiKnowledgeService({ documentIds })
    ElMessage.success(`已提交删除 ${result.data?.deletedCount || 0} 个分片`)
  } finally {
    deleting.value = false
  }
}

function formatScore(score) {
  return typeof score === 'number' ? score.toFixed(3) : '-'
}
</script>

<style scoped lang="scss">
.ai-knowledge-page {
  display: flex;
  flex-direction: column;
  gap: 22px;
}

.knowledge-section {
  border-bottom: 1px solid #ebeef5;
  padding-bottom: 20px;
}

.section-title {
  color: #303133;
  font-size: 16px;
  font-weight: 600;
  margin-bottom: 16px;
}
</style>
