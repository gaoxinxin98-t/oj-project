<template>
  <el-drawer v-model="visibleDrawer" :destroy-on-close="true" :with-header="false" size="50%">
    <el-form :model="formQuestion" ref="formRef">
      <el-form-item label="题目标题:">
        <el-input style="width:387px !important" v-model="formQuestion.title" placeholder="请输入标题"></el-input>
      </el-form-item>
      <el-form-item label="题目难度:">
        <QuestionSelector style="width:387px !important" v-model="formQuestion.difficulty" width="100%"
          placeholder="请选择题目难度">
        </QuestionSelector>
      </el-form-item>
      <el-form-item label="AI辅助:">
        <div class="ai-admin-actions">
          <el-button :icon="MagicStick" :loading="aiLoading && aiMode === 'optimize'" plain type="primary"
            @click="openAi('optimize')">优化题面</el-button>
          <el-button :icon="CollectionTag" :loading="aiLoading && aiMode === 'tags'" plain type="success"
            @click="openAi('tags')">推荐标签</el-button>
          <el-button :icon="Document" :loading="aiLoading && aiMode === 'solution'" plain type="warning"
            @click="openAi('solution')">生成题解</el-button>
          <el-button :icon="Tickets" :loading="aiLoading && aiMode === 'cases'" plain type="info"
            @click="openAi('cases')">生成用例</el-button>
        </div>
      </el-form-item>
      <el-form-item label="时间限制（单位毫秒）:">
        <el-input style="width:300px !important" v-model="formQuestion.timeLimit" placeholder="请输入时间限制"></el-input>
      </el-form-item>
      <el-form-item label="空间限制（单位字节）:">
        <el-input style="width:300px !important" v-model="formQuestion.spaceLimit" placeholder="请输入空间限制"></el-input>
      </el-form-item>
      <el-form-item label="题目内容:">
        <div class="editor">
          <quill-editor placeholder="请输入题目内容" v-model:content="formQuestion.content" content-type="html"></quill-editor>
        </div>
      </el-form-item>
      <el-form-item label="题目用例:">
        <el-input style="width:387px !important" v-model="formQuestion.questionCase" placeholder="请输入题目用例"></el-input>
      </el-form-item>
      <el-form-item label="默认代码块:">
        <code-editor @update:value="handleEditorContent" ref="defaultCodeRef"></code-editor>
      </el-form-item>
      <el-form-item label="main函数:">
        <code-editor @update:value="handleEditorMainFunc" ref="mainFucRef"></code-editor>
      </el-form-item>
      <el-form-item>
        <el-button class="question-button" type="primary" plain @click="onSubmit()">发布</el-button>
      </el-form-item>
    </el-form>
  </el-drawer>

  <el-dialog v-model="aiDialogVisible" :title="aiTitle" append-to-body width="640px">
    <div v-loading="aiLoading" class="ai-admin-result">
      <div v-if="aiError" class="ai-admin-error">{{ aiError }}</div>
      <template v-else>
        <div v-if="aiMode === 'optimize'" class="ai-admin-preview" v-html="aiAnswer"></div>
        <pre v-else-if="aiMode === 'solution'" class="ai-admin-answer">{{ aiAnswer }}</pre>
        <pre v-else class="ai-admin-answer">{{ formattedAiAnswer }}</pre>
        <div v-if="aiMeta" class="ai-admin-meta">
          {{ aiMeta.model }} · prompt {{ aiMeta.promptTokens || 0 }} · completion {{ aiMeta.completionTokens || 0 }}
        </div>
      </template>
    </div>
    <template #footer>
      <el-button :icon="CopyDocument" :disabled="!aiAnswer || aiLoading" @click="copyAiAnswer">复制</el-button>
      <el-button v-if="aiMode === 'optimize'" :icon="Check" :disabled="!aiAnswer || aiLoading" type="primary"
        @click="applyOptimizedContent">应用到题目内容</el-button>
      <el-button v-if="aiMode === 'tags' && recommendedDifficulty" :icon="Check" :disabled="aiLoading" type="primary"
        @click="applyRecommendedDifficulty">应用推荐难度</el-button>
      <el-button v-if="aiMode === 'cases'" :icon="Check" :disabled="!aiAnswer || aiLoading" type="primary"
        @click="applyGeneratedCases">应用到题目用例</el-button>
      <el-button v-if="aiStreaming" :icon="Close" type="danger" plain @click="stopAiStream">停止生成</el-button>
      <el-button :icon="Refresh" :loading="aiLoading" @click="rerunAi">重新生成</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { QuillEditor } from '@vueup/vue-quill'
import '@vueup/vue-quill/dist/vue-quill.snow.css'
import { Check, Close, CollectionTag, CopyDocument, Document, MagicStick, Refresh, Tickets } from '@element-plus/icons-vue'
import CodeEditor from './CodeEditor.vue'
import QuestionSelector from './QuestionSelector.vue';
import { computed, ref, reactive } from 'vue';
import { addQuestionService, getQuestionDetailService, editQuestionService } from '@/apis/question';
import {
  generateQuestionCasesService,
  generateQuestionSolutionService,
  optimizeQuestionService,
  recommendQuestionTagsService,
  streamQuestionSolutionService
} from '@/apis/ai';

const visibleDrawer = ref(false)
const formQuestion = reactive({
  questionId: '',
  title: '',
  difficulty: '',
  content: '',
  questionCase: '',
  timeLimit: '',
  spaceLimit: '',
  defaultCode: '',
  mainFuc: ''
})

const defaultCodeRef = ref()
const mainFucRef = ref()
const aiDialogVisible = ref(false)
const aiLoading = ref(false)
const aiMode = ref('')
const aiAnswer = ref('')
const aiError = ref('')
const aiMeta = ref(null)
const tagRecommendation = ref(null)
const aiStreaming = ref(false)
let aiAbortController = null

const aiTitle = computed(() => {
  if (aiMode.value === 'optimize') {
    return 'AI 题面优化'
  }
  if (aiMode.value === 'solution') {
    return 'AI 题解草稿'
  }
  if (aiMode.value === 'cases') {
    return 'AI 用例草稿'
  }
  return 'AI 标签推荐'
})

const formattedAiAnswer = computed(() => {
  if (!aiAnswer.value) {
    return ''
  }
  try {
    return JSON.stringify(JSON.parse(normalizeJsonText(aiAnswer.value)), null, 2)
  } catch (e) {
    return aiAnswer.value
  }
})

const recommendedDifficulty = computed(() => {
  return tagRecommendation.value?.difficulty
})

async function open(questionId) {
  visibleDrawer.value = true
  for (const key in formQuestion) {
    if (formQuestion.hasOwnProperty(key)) {
      formQuestion[key] = '';
    }
  }
  if (questionId) {
    const questionDetail = await getQuestionDetailService(questionId)
    Object.assign(formQuestion, questionDetail.data)
    defaultCodeRef.value.setAceCode(formQuestion.defaultCode)
    mainFucRef.value.setAceCode(formQuestion.mainFuc)
  }
}

defineExpose({
  open
})

function validate() {
  let msg = ''
  if (!formQuestion.title) {
    msg = '请添加题目标题'
  } else if (formQuestion.difficulty == '') {
    msg = '请选择题目难度'
  } else if (!formQuestion.timeLimit) {
    msg = '请输入时间限制'
  } else if (!formQuestion.spaceLimit) {
    msg = '请输入空间限制'
  } else if (!formQuestion.content) {
    msg = '请输入题目内容信息'
  } else if (!formQuestion.questionCase) {
    msg = '请输入题目用例名称'
  } else if (!formQuestion.defaultCode) {
    msg = '请输入默认代码'
  } else if (!formQuestion.mainFuc) {
    msg = '请输入main函数'
  } else {
    msg = ''
  }
  return msg

}
const emit = defineEmits(['success'])
async function onSubmit() {
  const errorMessage = validate()
  if (errorMessage) {
    ElMessage.error(errorMessage);
    return false
  }
  const fd = new FormData()
  for (let key in formQuestion) {
    fd.append(key, formQuestion[key])
  }
  console.log(formQuestion)
  if (formQuestion.questionId) {
    //编辑题目请求
    await editQuestionService(fd)
    ElMessage.success('编辑成功')
    emit('success', 'edit')
  } else {
    await addQuestionService(fd)
    ElMessage.success('添加成功')
    emit('success', 'add')
  }
  visibleDrawer.value = false
}

function handleEditorContent(content) {
  formQuestion.defaultCode = content
}

function handleEditorMainFunc(content) {
  formQuestion.mainFuc = content
}

async function openAi(mode) {
  stopAiStream()
  const errorMessage = validateAiInput()
  if (errorMessage) {
    ElMessage.error(errorMessage)
    return
  }
  aiMode.value = mode
  aiDialogVisible.value = true
  await runAiRequest()
}

async function rerunAi() {
  await runAiRequest()
}

async function runAiRequest() {
  aiLoading.value = true
  aiError.value = ''
  aiAnswer.value = ''
  aiMeta.value = null
  tagRecommendation.value = null
  try {
    const payload = buildAiPayload()
    if (aiMode.value === 'solution') {
      aiAbortController = new AbortController()
      aiStreaming.value = true
      await streamQuestionSolutionService(payload, (chunk) => {
        aiAnswer.value += chunk
        aiLoading.value = false
      }, aiAbortController.signal)
      return
    }
    const result = await requestAi(payload)
    aiMeta.value = result.data
    aiAnswer.value = result.data?.answer || ''
    tagRecommendation.value = parseTagRecommendation(aiAnswer.value)
  } catch (e) {
    if (e.name !== 'AbortError') {
      aiError.value = e.message || 'AI 助手暂不可用'
    }
  } finally {
    aiLoading.value = false
    aiStreaming.value = false
    aiAbortController = null
  }
}

function validateAiInput() {
  if (!formQuestion.title) {
    return '请先填写题目标题'
  }
  if (!formQuestion.content) {
    return '请先填写题目内容'
  }
  return ''
}

function buildAiPayload() {
  return {
    questionId: formQuestion.questionId || null,
    title: formQuestion.title,
    difficulty: formQuestion.difficulty || null,
    timeLimit: formQuestion.timeLimit || null,
    spaceLimit: formQuestion.spaceLimit || null,
    content: formQuestion.content,
    questionCase: formQuestion.questionCase,
    defaultCode: formQuestion.defaultCode,
    mainFuc: formQuestion.mainFuc,
  }
}

function requestAi(payload) {
  if (aiMode.value === 'optimize') {
    return optimizeQuestionService(payload)
  }
  if (aiMode.value === 'tags') {
    return recommendQuestionTagsService(payload)
  }
  if (aiMode.value === 'solution') {
    return generateQuestionSolutionService(payload)
  }
  return generateQuestionCasesService(payload)
}

function applyOptimizedContent() {
  formQuestion.content = aiAnswer.value
  ElMessage.success('已应用到题目内容')
}

function applyRecommendedDifficulty() {
  formQuestion.difficulty = Number(recommendedDifficulty.value)
  ElMessage.success('已应用推荐难度')
}

function applyGeneratedCases() {
  const normalizedCases = normalizeJsonText(aiAnswer.value)
  try {
    const parsedCases = JSON.parse(normalizedCases)
    if (!Array.isArray(parsedCases)) {
      ElMessage.error('AI 用例不是 JSON 数组，请先人工调整')
      return
    }
  } catch (e) {
    ElMessage.error('AI 用例 JSON 格式无效，请先人工调整')
    return
  }
  formQuestion.questionCase = normalizedCases
  ElMessage.success('已应用到题目用例')
}

function stopAiStream() {
  if (aiAbortController) {
    aiAbortController.abort()
    aiAbortController = null
  }
  aiStreaming.value = false
}

async function copyAiAnswer() {
  if (!aiAnswer.value) {
    return
  }
  await navigator.clipboard.writeText(aiAnswer.value)
  ElMessage.success('已复制')
}

function parseTagRecommendation(answer) {
  try {
    return JSON.parse(normalizeJsonText(answer))
  } catch (e) {
    return null
  }
}

function normalizeJsonText(value) {
  return value
    .replace(/^```json\s*/i, '')
    .replace(/^```\s*/i, '')
    .replace(/\s*```$/i, '')
    .trim()
}

</script>

<style lang="scss">
.question-button {
  width: 200px;
}

.ai-admin-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.ai-admin-result {
  min-height: 180px;
}

.ai-admin-preview {
  max-height: 420px;
  overflow: auto;
  line-height: 1.7;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  padding: 12px;
  background: #fff;
}

.ai-admin-answer {
  max-height: 420px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  padding: 12px;
  background: #f8fafc;
}

.ai-admin-meta {
  margin-top: 8px;
  color: #64748b;
  font-size: 12px;
}

.ai-admin-error {
  color: #f56c6c;
}
</style>
