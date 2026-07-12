package com.bite.system.domain.question.es;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class QuestionES {

    private Long questionId;

    private String title;

    private Integer difficulty;

    private Long timeLimit;

    private Long spaceLimit;

    private String content;

    private String questionCase;

    private String mainFuc;

    private String defaultCode;

    private LocalDateTime createTime;
}
