package com.bite.ai.controller;

import com.bite.ai.domain.context.AiRequestContext;
import com.bite.ai.domain.dto.AdminCaseGenerateRequest;
import com.bite.ai.domain.dto.AdminKnowledgeDeleteRequest;
import com.bite.ai.domain.dto.AdminKnowledgeImportRequest;
import com.bite.ai.domain.dto.AdminKnowledgeSearchRequest;
import com.bite.ai.domain.dto.AdminQuestionOptimizeRequest;
import com.bite.ai.domain.dto.AdminSolutionGenerateRequest;
import com.bite.ai.domain.dto.AdminTagRecommendRequest;
import com.bite.ai.domain.dto.AiLogQueryRequest;
import com.bite.ai.domain.vo.AdminKnowledgeDeleteResponse;
import com.bite.ai.domain.vo.AdminKnowledgeImportResponse;
import com.bite.ai.domain.vo.AdminKnowledgeSearchResponse;
import com.bite.ai.domain.vo.AiLogPageResponse;
import com.bite.ai.domain.vo.AiResponse;
import com.bite.ai.domain.vo.ApiResponse;
import com.bite.ai.exception.AiException;
import com.bite.ai.service.AiAdminAssistantService;
import com.bite.ai.service.AiRequestLogService;
import com.bite.ai.service.KnowledgeAdminService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/ai/admin")
public class AiAdminController {

    private static final String ADMIN_IDENTITY = "2";

    private final AiAdminAssistantService aiAdminAssistantService;

    private final AiRequestLogService aiRequestLogService;

    private final KnowledgeAdminService knowledgeAdminService;

    public AiAdminController(AiAdminAssistantService aiAdminAssistantService,
                             AiRequestLogService aiRequestLogService,
                             KnowledgeAdminService knowledgeAdminService) {
        this.aiAdminAssistantService = aiAdminAssistantService;
        this.aiRequestLogService = aiRequestLogService;
        this.knowledgeAdminService = knowledgeAdminService;
    }

    @PostMapping("/question/optimize")
    public ApiResponse<AiResponse> optimizeQuestion(@RequestHeader("X-User-Id") Long userId,
                                                    @RequestHeader("X-User-Identity") String userIdentity,
                                                    @RequestHeader("Authorization") String authorization,
                                                    @RequestHeader(value = "X-Forwarded-For", required = false) String ip,
                                                    @Valid @RequestBody AdminQuestionOptimizeRequest request) {
        return ApiResponse.ok(aiAdminAssistantService.optimizeQuestion(
                new AiRequestContext(userId, ip, authorization), userIdentity, request));
    }

    @PostMapping("/tag/recommend")
    public ApiResponse<AiResponse> recommendTags(@RequestHeader("X-User-Id") Long userId,
                                                 @RequestHeader("X-User-Identity") String userIdentity,
                                                 @RequestHeader("Authorization") String authorization,
                                                 @RequestHeader(value = "X-Forwarded-For", required = false) String ip,
                                                 @Valid @RequestBody AdminTagRecommendRequest request) {
        return ApiResponse.ok(aiAdminAssistantService.recommendTags(
                new AiRequestContext(userId, ip, authorization), userIdentity, request));
    }

    @PostMapping("/solution/generate")
    public ApiResponse<AiResponse> generateSolution(@RequestHeader("X-User-Id") Long userId,
                                                    @RequestHeader("X-User-Identity") String userIdentity,
                                                    @RequestHeader("Authorization") String authorization,
                                                    @RequestHeader(value = "X-Forwarded-For", required = false) String ip,
                                                    @Valid @RequestBody AdminSolutionGenerateRequest request) {
        return ApiResponse.ok(aiAdminAssistantService.generateSolution(
                new AiRequestContext(userId, ip, authorization), userIdentity, request));
    }

    @PostMapping(value = "/solution/generate/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamGenerateSolution(@RequestHeader("X-User-Id") Long userId,
                                               @RequestHeader("X-User-Identity") String userIdentity,
                                               @RequestHeader("Authorization") String authorization,
                                               @RequestHeader(value = "X-Forwarded-For", required = false) String ip,
                                               @Valid @RequestBody AdminSolutionGenerateRequest request) {
        return aiAdminAssistantService.streamGenerateSolution(
                new AiRequestContext(userId, ip, authorization), userIdentity, request);
    }

    @PostMapping("/case/generate")
    public ApiResponse<AiResponse> generateCases(@RequestHeader("X-User-Id") Long userId,
                                                 @RequestHeader("X-User-Identity") String userIdentity,
                                                 @RequestHeader("Authorization") String authorization,
                                                 @RequestHeader(value = "X-Forwarded-For", required = false) String ip,
                                                 @Valid @RequestBody AdminCaseGenerateRequest request) {
        return ApiResponse.ok(aiAdminAssistantService.generateCases(
                new AiRequestContext(userId, ip, authorization), userIdentity, request));
    }

    @PostMapping("/log/list")
    public ApiResponse<AiLogPageResponse> listLogs(@RequestHeader("X-User-Identity") String userIdentity,
                                                   @RequestBody(required = false) AiLogQueryRequest request) {
        requireAdmin(userIdentity, "AI log query requires administrator permission");
        return ApiResponse.ok(aiRequestLogService.page(request));
    }

    @PostMapping("/knowledge/import")
    public ApiResponse<AdminKnowledgeImportResponse> importKnowledge(@RequestHeader("X-User-Identity") String userIdentity,
                                                                     @Valid @RequestBody AdminKnowledgeImportRequest request) {
        requireAdmin(userIdentity, "AI knowledge import requires administrator permission");
        return ApiResponse.ok(knowledgeAdminService.importDocument(request));
    }

    @PostMapping("/knowledge/search")
    public ApiResponse<AdminKnowledgeSearchResponse> searchKnowledge(@RequestHeader("X-User-Identity") String userIdentity,
                                                                     @Valid @RequestBody AdminKnowledgeSearchRequest request) {
        requireAdmin(userIdentity, "AI knowledge search requires administrator permission");
        return ApiResponse.ok(knowledgeAdminService.search(request));
    }

    @PostMapping("/knowledge/delete")
    public ApiResponse<AdminKnowledgeDeleteResponse> deleteKnowledge(@RequestHeader("X-User-Identity") String userIdentity,
                                                                     @Valid @RequestBody AdminKnowledgeDeleteRequest request) {
        requireAdmin(userIdentity, "AI knowledge delete requires administrator permission");
        return ApiResponse.ok(knowledgeAdminService.deleteDocuments(request));
    }

    private void requireAdmin(String userIdentity, String message) {
        if (!ADMIN_IDENTITY.equals(userIdentity)) {
            throw new AiException(message);
        }
    }
}
