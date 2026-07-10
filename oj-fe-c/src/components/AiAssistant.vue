<template>
  <el-drawer v-model="visible" :title="title" size="420px">
    <div class="ai-panel">
      <el-skeleton v-if="loading" :rows="8" animated />
      <el-alert v-else-if="error" :title="error" type="error" show-icon :closable="false" />
      <div v-else class="ai-answer">{{ answer }}</div>
      <div class="ai-footer">AI 内容仅供参考</div>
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

async function open(options) {
  visible.value = true
  loading.value = true
  title.value = options.title
  answer.value = ""
  error.value = ""
  try {
    const res = await options.request()
    answer.value = res.data?.answer || "暂无内容"
  } catch (e) {
    error.value = e.message || "AI 助手暂不可用"
  } finally {
    loading.value = false
  }
}

defineExpose({
  open,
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
}
</style>
