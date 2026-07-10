package com.bite.friend.domain.ai.vo;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AiQuestionContextVO {

    private Long questionId;

    private String title;

    private Integer difficulty;

    private Long timeLimit;

    private Long spaceLimit;

    private String content;

    private String questionCase;
}
