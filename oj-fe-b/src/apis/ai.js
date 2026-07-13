import service from '@/utils/request'
import { getToken } from '@/utils/cookie'

const AI_REQUEST_TIMEOUT = 60000

export function optimizeQuestionService(data) {
  return service({
    url: '/ai/admin/question/optimize',
    method: 'post',
    data,
    timeout: AI_REQUEST_TIMEOUT,
  })
}

export function recommendQuestionTagsService(data) {
  return service({
    url: '/ai/admin/tag/recommend',
    method: 'post',
    data,
    timeout: AI_REQUEST_TIMEOUT,
  })
}

export function generateQuestionSolutionService(data) {
  return service({
    url: '/ai/admin/solution/generate',
    method: 'post',
    data,
    timeout: AI_REQUEST_TIMEOUT,
  })
}

export function generateQuestionCasesService(data) {
  return service({
    url: '/ai/admin/case/generate',
    method: 'post',
    data,
    timeout: AI_REQUEST_TIMEOUT,
  })
}

export function getAiLogListService(data = {}) {
  return service({
    url: '/ai/admin/log/list',
    method: 'post',
    data,
  })
}

export function importAiKnowledgeService(data) {
  return service({
    url: '/ai/admin/knowledge/import',
    method: 'post',
    data,
    timeout: AI_REQUEST_TIMEOUT,
  })
}

export function searchAiKnowledgeService(data) {
  return service({
    url: '/ai/admin/knowledge/search',
    method: 'post',
    data,
    timeout: AI_REQUEST_TIMEOUT,
  })
}

export function deleteAiKnowledgeService(data) {
  return service({
    url: '/ai/admin/knowledge/delete',
    method: 'post',
    data,
    timeout: AI_REQUEST_TIMEOUT,
  })
}

export function streamQuestionSolutionService(data, onChunk, signal) {
  return streamAi('/ai/admin/solution/generate/stream', data, onChunk, signal)
}

async function streamAi(url, data, onChunk, signal) {
  const response = await fetch(`/dev-api${url}`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json;charset=utf-8',
      Authorization: `Bearer ${getToken()}`,
    },
    body: JSON.stringify(data),
    signal,
  })
  if (!response.ok || !response.body) {
    throw new Error('AI 助手暂不可用')
  }
  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  while (true) {
    const { value, done } = await reader.read()
    if (done) {
      break
    }
    buffer += decoder.decode(value, { stream: true })
    buffer = consumeStreamBuffer(buffer, onChunk)
  }
  const tail = decoder.decode()
  if (tail) {
    buffer += tail
  }
  if (buffer) {
    consumeStreamBuffer(`${buffer}\n\n`, onChunk)
  }
}

function consumeStreamBuffer(buffer, onChunk) {
  const events = buffer.split(/\r?\n\r?\n/)
  const rest = events.pop() || ''
  events.forEach((event) => {
    const lines = event.split(/\r?\n/)
    const dataLines = lines.filter((line) => line.startsWith('data:'))
    if (dataLines.length > 0) {
      dataLines.forEach((line) => onChunk(line.slice(5)))
    } else if (event.trim()) {
      onChunk(event)
    }
  })
  return rest
}
