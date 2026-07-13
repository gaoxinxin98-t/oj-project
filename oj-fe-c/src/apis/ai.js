import service from "@/utils/request";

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
