package com.bite.ai.controller;

import com.bite.ai.domain.context.AiRequestContext;
import com.bite.ai.domain.dto.QuestionExplainRequest;
import com.bite.ai.domain.dto.QuestionHintRequest;
import com.bite.ai.domain.vo.AiResponse;
import com.bite.ai.domain.vo.ApiResponse;
import com.bite.ai.service.AiAssistantService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/ai/question")
public class AiQuestionController {

    private final AiAssistantService aiAssistantService;

    public AiQuestionController(AiAssistantService aiAssistantService) {
        this.aiAssistantService = aiAssistantService;
    }

    @PostMapping("/explain")
    public ApiResponse<AiResponse> explain(@RequestHeader("X-User-Id") Long userId,
                                           @RequestHeader("Authorization") String authorization,
                                           @RequestHeader(value = "X-Forwarded-For", required = false) String ip,
                                           @Valid @RequestBody QuestionExplainRequest request) {
        return ApiResponse.ok(aiAssistantService.explainQuestion(new AiRequestContext(userId, ip, authorization), request));
    }

    @PostMapping("/hint")
    public ApiResponse<AiResponse> hint(@RequestHeader("X-User-Id") Long userId,
                                        @RequestHeader("Authorization") String authorization,
                                        @RequestHeader(value = "X-Forwarded-For", required = false) String ip,
                                        @Valid @RequestBody QuestionHintRequest request) {
        return ApiResponse.ok(aiAssistantService.hintQuestion(new AiRequestContext(userId, ip, authorization), request));
    }

    @PostMapping(value = "/explain/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamExplain(@RequestHeader("X-User-Id") Long userId,
                                      @RequestHeader("Authorization") String authorization,
                                      @RequestHeader(value = "X-Forwarded-For", required = false) String ip,
                                      @Valid @RequestBody QuestionExplainRequest request) {
        return aiAssistantService.streamExplainQuestion(new AiRequestContext(userId, ip, authorization), request);
    }
}
