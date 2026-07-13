<template>
  <el-drawer v-model="visible" :title="title" size="420px">
    <div class="ai-panel">
      <el-skeleton v-if="loading && !answer" :rows="8" animated />
      <el-alert v-else-if="error" :title="error" type="error" show-icon :closable="false" />
      <div v-else class="ai-answer">{{ answer }}</div>
      <div class="ai-footer">
        <span>AI 内容仅供参考</span>
        <el-button v-if="streaming" size="small" type="danger" plain @click="stop">停止生成</el-button>
      </div>
    </div>
  </el-drawer>
</template>

<script setup>
import { ref } from "vue"

const visible = ref(false)
const loading = ref(false)
const title = ref("AI 助手")
const answer = ref("")
const error = ref("")
const streaming = ref(false)
let abortController = null

async function open(options) {
  // 1. 打开抽屉并重置上一次 AI 回复状态。
  stop()
  visible.value = true
  loading.value = true
  title.value = options.title
  answer.value = ""
  error.value = ""
  try {
    if (options.stream) {
      streaming.value = true
      abortController = new AbortController()
      await options.stream((chunk) => {
        answer.value += chunk
        loading.value = false
      }, abortController.signal)
      if (!answer.value) {
        answer.value = "暂无内容"
      }
    } else {
      // 2. 执行调用方传进来的具体 AI 请求。
      const res = await options.request()
      // 3. 统一从响应 data.answer 中取模型回复并展示。
      answer.value = res.data?.answer || "暂无内容"
    }
  } catch (e) {
    // 4. 请求失败时只展示友好错误，不暴露后端异常细节。
    if (e.name !== "AbortError") {
      error.value = e.message || "AI 助手暂不可用"
    }
  } finally {
    loading.value = false
    streaming.value = false
    abortController = null
  }
}

function stop() {
  if (abortController) {
    abortController.abort()
    abortController = null
  }
  streaming.value = false
}

defineExpose({
  open,
  stop,
})
</script>

<style lang="scss" scoped>
.ai-panel {
  min-height: 100%;
  display: flex;
  flex-direction: column;
}

.ai-answer {
  flex: 1;
  color: #1f2937;
  font-size: 15px;
  line-height: 1.8;
  white-space: pre-wrap;
  word-break: break-word;
}

.ai-footer {
  margin-top: 20px;
  color: #909399;
  font-size: 12px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}
</style>
