package com.bite.friend.controller.internal;

import cn.hutool.core.util.StrUtil;
import com.bite.common.core.domain.R;
import com.bite.common.core.enums.ResultCode;
import com.bite.common.security.exception.ServiceException;
import com.bite.friend.domain.ai.vo.AiQuestionContextVO;
import com.bite.friend.domain.ai.vo.AiSubmissionContextVO;
import com.bite.friend.service.question.IQuestionService;
import com.bite.friend.service.user.IUserQuestionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/ai")
public class AiContextController {

    @Value("${oj.ai.internal-token:}")
    private String internalToken;

    @Autowired
    private IQuestionService questionService;

    @Autowired
    private IUserQuestionService userQuestionService;

    @GetMapping("/question-context")
    public R<AiQuestionContextVO> questionContext(@RequestParam Long questionId,
                                                  @RequestHeader("X-Internal-Token") String requestToken) {
        // 1. 先校验服务间 token，确认调用方是 oj-ai-service。
        checkInternalToken(requestToken);
        // 2. 返回题目上下文，具体字段脱敏在 QuestionServiceImpl 中完成。
        return R.ok(questionService.aiQuestionContext(questionId));
    }

    @GetMapping("/submission-context")
    public R<AiSubmissionContextVO> submissionContext(@RequestParam Long questionId,
                                                      @RequestParam Long submissionId,
                                                      @RequestHeader("X-Internal-Token") String requestToken) {
        // 1. 提交上下文包含用户代码，必须先校验内部调用身份。
        checkInternalToken(requestToken);
        // 2. 返回当前用户自己的提交上下文，具体归属校验在 UserQuestionServiceImpl 中完成。
        return R.ok(userQuestionService.aiSubmissionContext(questionId, submissionId));
    }

    private void checkInternalToken(String requestToken) {
        // 内部上下文接口只允许 oj-ai-service 调用，不能作为公开数据接口暴露。
        if (StrUtil.isBlank(internalToken) || !internalToken.equals(requestToken)) {
            throw new ServiceException(ResultCode.FAILED_UNAUTHORIZED);
        }
    }
}
