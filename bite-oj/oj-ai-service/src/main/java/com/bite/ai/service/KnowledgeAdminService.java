package com.bite.ai.service;

import com.bite.ai.config.AiProperties;
import com.bite.ai.domain.dto.AdminKnowledgeDeleteRequest;
import com.bite.ai.domain.dto.AdminKnowledgeImportRequest;
import com.bite.ai.domain.dto.AdminKnowledgeSearchRequest;
import com.bite.ai.domain.vo.AdminKnowledgeDeleteResponse;
import com.bite.ai.domain.vo.AdminKnowledgeImportResponse;
import com.bite.ai.domain.vo.AdminKnowledgeSearchResponse;
import com.bite.ai.exception.AiException;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class KnowledgeAdminService {

    private static final int MIN_CHUNK_SIZE = 200;

    private final AiProperties properties;

    private final ObjectProvider<VectorStore> vectorStoreProvider;

    public KnowledgeAdminService(AiProperties properties, ObjectProvider<VectorStore> vectorStoreProvider) {
        this.properties = properties;
        this.vectorStoreProvider = vectorStoreProvider;
    }

    public AdminKnowledgeImportResponse importDocument(AdminKnowledgeImportRequest request) {
        VectorStore vectorStore = requireRedisStackVectorStore();
        String docId = normalizeDocId(request.docId());
        List<String> chunks = splitContent(request.content());
        if (chunks.isEmpty()) {
            throw new AiException("knowledge content is empty");
        }
        List<Document> documents = new ArrayList<>(chunks.size());
        List<String> documentIds = new ArrayList<>(chunks.size());
        for (int index = 0; index < chunks.size(); index++) {
            String documentId = "%s:%04d".formatted(docId, index + 1);
            documentIds.add(documentId);
            documents.add(Document.builder()
                    .id(documentId)
                    .text(chunks.get(index))
                    .metadata(buildMetadata(request, docId, index + 1, chunks.size()))
                    .build());
        }
        vectorStore.add(documents);
        return new AdminKnowledgeImportResponse(docId, documents.size(), documentIds);
    }

    public AdminKnowledgeDeleteResponse deleteDocuments(AdminKnowledgeDeleteRequest request) {
        VectorStore vectorStore = requireRedisStackVectorStore();
        List<String> documentIds = request.documentIds().stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .toList();
        if (documentIds.isEmpty()) {
            throw new AiException("documentIds is required");
        }
        vectorStore.delete(documentIds);
        return new AdminKnowledgeDeleteResponse(documentIds.size(), documentIds);
    }

    public AdminKnowledgeSearchResponse search(AdminKnowledgeSearchRequest request) {
        VectorStore vectorStore = requireRedisStackVectorStore();
        AiProperties.RedisStack redisStack = properties.getRag().getRedisStack();
        int topK = request.topK() == null ? redisStack.getTopK() : request.topK();
        double similarityThreshold = request.similarityThreshold() == null
                ? redisStack.getSimilarityThreshold()
                : request.similarityThreshold();
        List<Document> documents = vectorStore.similaritySearch(SearchRequest.builder()
                .query(request.query())
                .topK(topK)
                .similarityThreshold(similarityThreshold)
                .build());
        if (documents == null || documents.isEmpty()) {
            return new AdminKnowledgeSearchResponse(List.of());
        }
        List<AdminKnowledgeSearchResponse.Result> results = documents.stream()
                .map(document -> new AdminKnowledgeSearchResponse.Result(
                        document.getId(),
                        document.getText(),
                        document.getScore(),
                        document.getMetadata()))
                .toList();
        return new AdminKnowledgeSearchResponse(results);
    }

    private VectorStore requireRedisStackVectorStore() {
        AiProperties.Rag rag = properties.getRag();
        if (rag == null || !rag.isEnabled() || rag.getRedisStack() == null || !rag.getRedisStack().isEnabled()) {
            throw new AiException("Redis Stack RAG is disabled");
        }
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) {
            throw new AiException("Redis Stack VectorStore is not configured; configure Redis Stack and an EmbeddingModel");
        }
        return vectorStore;
    }

    private Map<String, Object> buildMetadata(AdminKnowledgeImportRequest request, String docId,
                                              int chunkIndex, int chunkCount) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("doc_id", docId);
        metadata.put("title", request.title());
        metadata.put("doc_type", StringUtils.hasText(request.docType()) ? request.docType().trim() : "manual");
        metadata.put("source_ref", StringUtils.hasText(request.sourceRef()) ? request.sourceRef().trim() : "");
        metadata.put("chunk_index", chunkIndex);
        metadata.put("chunk_count", chunkCount);
        metadata.put("imported_at", LocalDateTime.now().toString());
        if (request.metadata() != null && !request.metadata().isEmpty()) {
            request.metadata().forEach((key, value) -> {
                if (StringUtils.hasText(key) && value != null) {
                    metadata.put(key.trim(), normalizeMetadataValue(value));
                }
            });
        }
        return metadata;
    }

    private Object normalizeMetadataValue(Object value) {
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        return String.valueOf(value);
    }

    private String normalizeDocId(String docId) {
        String source = StringUtils.hasText(docId) ? docId.trim() : UUID.randomUUID().toString();
        return source.replaceAll("[^a-zA-Z0-9._:-]", "_");
    }

    private List<String> splitContent(String content) {
        String text = content == null ? "" : content.trim();
        if (!StringUtils.hasText(text)) {
            return List.of();
        }
        AiProperties.RedisStack redisStack = properties.getRag().getRedisStack();
        int chunkSize = Math.max(MIN_CHUNK_SIZE, redisStack.getChunkSize());
        int chunkOverlap = Math.max(0, Math.min(redisStack.getChunkOverlap(), chunkSize / 2));
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(text.length(), start + chunkSize);
            String chunk = text.substring(start, end).trim();
            if (StringUtils.hasText(chunk)) {
                chunks.add(chunk);
            }
            if (end >= text.length()) {
                break;
            }
            start = Math.max(start + 1, end - chunkOverlap);
        }
        return chunks;
    }
}
