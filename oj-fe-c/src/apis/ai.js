import service from "@/utils/request";

const AI_REQUEST_TIMEOUT = 60000;

export function explainQuestionService(questionId) {
  return service({
    url: "/ai/question/explain",
    method: "post",
    data: { questionId },
    timeout: AI_REQUEST_TIMEOUT,
  });
}

export function hintQuestionService(questionId, level) {
  return service({
    url: "/ai/question/hint",
    method: "post",
    data: { questionId, level },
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
