package com.bite.ai.controller;

import com.bite.ai.domain.context.AiRequestContext;
import com.bite.ai.domain.dto.SubmissionAnalyzeRequest;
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
@RequestMapping("/ai/submission")
public class AiSubmissionController {

    private final AiAssistantService aiAssistantService;

    public AiSubmissionController(AiAssistantService aiAssistantService) {
        this.aiAssistantService = aiAssistantService;
    }

    @PostMapping("/analyze")
    public ApiResponse<AiResponse> analyze(@RequestHeader("X-User-Id") Long userId,
                                           @RequestHeader("Authorization") String authorization,
                                           @RequestHeader(value = "X-Forwarded-For", required = false) String ip,
                                           @Valid @RequestBody SubmissionAnalyzeRequest request) {
        return ApiResponse.ok(aiAssistantService.analyzeSubmission(new AiRequestContext(userId, ip, authorization), request));
    }

    @PostMapping(value = "/analyze/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamAnalyze(@RequestHeader("X-User-Id") Long userId,
                                      @RequestHeader("Authorization") String authorization,
                                      @RequestHeader(value = "X-Forwarded-For", required = false) String ip,
                                      @Valid @RequestBody SubmissionAnalyzeRequest request) {
        return aiAssistantService.streamAnalyzeSubmission(new AiRequestContext(userId, ip, authorization), request);
    }
}
