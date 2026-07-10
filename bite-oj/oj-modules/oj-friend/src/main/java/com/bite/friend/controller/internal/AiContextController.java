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
        checkInternalToken(requestToken);
        return R.ok(questionService.aiQuestionContext(questionId));
    }

    @GetMapping("/submission-context")
    public R<AiSubmissionContextVO> submissionContext(@RequestParam Long questionId,
                                                      @RequestParam Long submissionId,
                                                      @RequestHeader("X-Internal-Token") String requestToken) {
        checkInternalToken(requestToken);
        return R.ok(userQuestionService.aiSubmissionContext(questionId, submissionId));
    }

    private void checkInternalToken(String requestToken) {
        if (StrUtil.isBlank(internalToken) || !internalToken.equals(requestToken)) {
            throw new ServiceException(ResultCode.FAILED_UNAUTHORIZED);
        }
    }
}
