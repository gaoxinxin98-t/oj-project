package com.bite.friend.domain.ai.vo;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AiSubmissionContextVO {

    private Long submissionId;

    private Long questionId;

    private Long userId;

    private Long examId;

    private Integer programType;

    private String userCode;

    private String exeMessage;

    private String caseJudgeRes;
}
