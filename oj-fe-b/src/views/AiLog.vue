<template>
  <el-form :model="params" inline>
    <el-form-item label="场景">
      <el-select v-model="params.scene" clearable placeholder="全部场景" style="width: 220px">
        <el-option v-for="item in sceneOptions" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
    </el-form-item>
    <el-form-item label="状态">
      <el-select v-model="params.status" clearable placeholder="全部状态" style="width: 120px">
        <el-option label="成功" value="SUCCESS" />
        <el-option label="失败" value="FAILED" />
      </el-select>
    </el-form-item>
    <el-form-item label="用户ID">
      <el-input v-model="params.userId" clearable placeholder="用户ID" style="width: 160px" />
    </el-form-item>
    <el-form-item label="题目ID">
      <el-input v-model="params.questionId" clearable placeholder="题目ID" style="width: 160px" />
    </el-form-item>
    <el-form-item>
      <el-button type="primary" plain @click="onSearch">搜索</el-button>
      <el-button plain type="info" @click="onReset">重置</el-button>
    </el-form-item>
  </el-form>

  <el-table v-loading="loading" height="560px" :data="logList">
    <el-table-column prop="id" label="请求ID" width="180" />
    <el-table-column prop="scene" label="场景" min-width="190">
      <template #default="{ row }">{{ sceneLabel(row.scene) }}</template>
    </el-table-column>
    <el-table-column prop="status" label="状态" width="90">
      <template #default="{ row }">
        <el-tag :type="row.status === 'SUCCESS' ? 'success' : 'danger'">{{ row.status }}</el-tag>
      </template>
    </el-table-column>
    <el-table-column prop="userId" label="用户ID" width="150" />
    <el-table-column prop="questionId" label="题目ID" width="150" />
    <el-table-column prop="modelName" label="模型" width="150" />
    <el-table-column label="Token" width="170">
      <template #default="{ row }">
        {{ row.promptTokens || 0 }} / {{ row.completionTokens || 0 }} / {{ row.totalTokens || 0 }}
      </template>
    </el-table-column>
    <el-table-column prop="latencyMs" label="耗时(ms)" width="100" />
    <el-table-column prop="createdTime" label="创建时间" width="190" />
    <el-table-column prop="errorMessage" label="错误摘要" min-width="220" show-overflow-tooltip />
  </el-table>

  <el-pagination
    background
    size="small"
    layout="total, sizes, prev, pager, next, jumper"
    :total="total"
    v-model:current-page="params.pageNum"
    v-model:page-size="params.pageSize"
    :page-sizes="[10, 20, 50, 100]"
    @size-change="getAiLogList"
    @current-change="getAiLogList"
  />
</template>

<script setup>
import { reactive, ref } from 'vue'
import { getAiLogListService } from '@/apis/ai'

const sceneOptions = [
  { label: '题目解释', value: 'QUESTION_EXPLAIN' },
  { label: '分层提示', value: 'QUESTION_HINT' },
  { label: '提交分析', value: 'SUBMISSION_ANALYZE' },
  { label: '题面优化', value: 'ADMIN_QUESTION_OPTIMIZE' },
  { label: '标签推荐', value: 'ADMIN_TAG_RECOMMEND' },
  { label: '题解草稿', value: 'ADMIN_SOLUTION_GENERATE' },
  { label: '用例草稿', value: 'ADMIN_CASE_GENERATE' },
]

const params = reactive({
  pageNum: 1,
  pageSize: 10,
  scene: '',
  status: '',
  userId: '',
  questionId: '',
})

const logList = ref([])
const total = ref(0)
const loading = ref(false)

getAiLogList()

async function getAiLogList() {
  loading.value = true
  try {
    const result = await getAiLogListService(buildParams())
    logList.value = result.data?.rows || []
    total.value = Number(result.data?.total || 0)
  } finally {
    loading.value = false
  }
}

function buildParams() {
  return {
    ...params,
    userId: params.userId ? Number(params.userId) : null,
    questionId: params.questionId ? Number(params.questionId) : null,
  }
}

function onSearch() {
  params.pageNum = 1
  getAiLogList()
}

function onReset() {
  params.pageNum = 1
  params.pageSize = 10
  params.scene = ''
  params.status = ''
  params.userId = ''
  params.questionId = ''
  getAiLogList()
}

function sceneLabel(scene) {
  const item = sceneOptions.find(option => option.value === scene)
  return item ? item.label : scene
}
</script>
