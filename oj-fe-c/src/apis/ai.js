import service from "@/utils/request";

export function explainQuestionService(questionId) {
  return service({
    url: "/ai/question/explain",
    method: "post",
    data: { questionId },
  });
}

export function hintQuestionService(questionId, level) {
  return service({
    url: "/ai/question/hint",
    method: "post",
    data: { questionId, level },
  });
}

export function analyzeSubmissionService(questionId, submissionId) {
  return service({
    url: "/ai/submission/analyze",
    method: "post",
    data: { questionId, submissionId },
  });
}
