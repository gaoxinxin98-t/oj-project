import service from "@/utils/request";
import { getToken } from "@/utils/cookie";

const AI_REQUEST_TIMEOUT = 60000;

function withExamId(data, examId) {
  // 考试场景把 examId 一起传给后端，后端会做禁用兜底。
  return examId ? { ...data, examId } : data;
}

export function explainQuestionService(questionId, examId) {
  return service({
    url: "/ai/question/explain",
    method: "post",
    data: withExamId({ questionId }, examId),
    timeout: AI_REQUEST_TIMEOUT,
  });
}

export function hintQuestionService(questionId, level, examId) {
  return service({
    url: "/ai/question/hint",
    method: "post",
    data: withExamId({ questionId, level }, examId),
    timeout: AI_REQUEST_TIMEOUT,
  });
}

export function analyzeSubmissionService(questionId, submissionId) {
  return service({
    url: "/ai/submission/analyze",
    method: "post",
    data: { questionId, submissionId },
    timeout: AI_REQUEST_TIMEOUT,
  });
}

export function streamExplainQuestionService(questionId, examId, onChunk, signal) {
  return streamAi("/ai/question/explain/stream", withExamId({ questionId }, examId), onChunk, signal);
}

export function streamAnalyzeSubmissionService(questionId, submissionId, onChunk, signal) {
  return streamAi("/ai/submission/analyze/stream", { questionId, submissionId }, onChunk, signal);
}

async function streamAi(url, data, onChunk, signal) {
  const response = await fetch(`/dev-api${url}`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json;charset=utf-8",
      Authorization: `Bearer ${getToken()}`,
    },
    body: JSON.stringify(data),
    signal,
  });
  if (!response.ok || !response.body) {
    throw new Error("AI 助手暂不可用");
  }
  const reader = response.body.getReader();
  const decoder = new TextDecoder("utf-8");
  let buffer = "";
  while (true) {
    const { value, done } = await reader.read();
    if (done) {
      break;
    }
    buffer += decoder.decode(value, { stream: true });
    buffer = consumeStreamBuffer(buffer, onChunk);
  }
  const tail = decoder.decode();
  if (tail) {
    buffer += tail;
  }
  if (buffer) {
    consumeStreamBuffer(`${buffer}\n\n`, onChunk);
  }
}

function consumeStreamBuffer(buffer, onChunk) {
  const events = buffer.split(/\r?\n\r?\n/);
  const rest = events.pop() || "";
  events.forEach((event) => {
    const lines = event.split(/\r?\n/);
    const dataLines = lines.filter((line) => line.startsWith("data:"));
    if (dataLines.length > 0) {
      dataLines.forEach((line) => onChunk(line.slice(5)));
    } else if (event.trim()) {
      onChunk(event);
    }
  });
  return rest;
}
