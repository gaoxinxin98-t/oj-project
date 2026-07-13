package com.bite.ai.service;

import com.bite.ai.config.AiProperties;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class KnowledgeService {

    private static final List<KnowledgeEntry> ENTRIES = List.of(
            new KnowledgeEntry("数组", List.of("数组", "下标", "序列"),
                    "数组题重点检查下标边界、空数组、重复元素和遍历顺序。"),
            new KnowledgeEntry("哈希表", List.of("哈希", "map", "Map", "字典", "两数之和"),
                    "哈希表常用于把查找从 O(n) 降到均摊 O(1)，需要说明键值含义和重复元素处理。"),
            new KnowledgeEntry("双指针", List.of("双指针", "左右指针", "滑动窗口", "窗口"),
                    "双指针适合有序数组、区间收缩和连续子数组窗口问题，注意指针移动条件。"),
            new KnowledgeEntry("动态规划", List.of("动态规划", "dp", "最优", "状态转移"),
                    "动态规划题应明确状态定义、初始化、转移方程、遍历顺序和边界。"),
            new KnowledgeEntry("图搜索", List.of("图", "bfs", "dfs", "连通", "路径"),
                    "图搜索题应说明建图方式、访问标记、队列/递归边界以及复杂度。"),
            new KnowledgeEntry("排序", List.of("排序", "第k", "中位数"),
                    "排序类题目需说明排序依据、稳定性是否相关，以及是否能用更优选择算法。")
    );

    private final AiProperties properties;

    private final ObjectProvider<VectorStore> vectorStoreProvider;

    public KnowledgeService(AiProperties properties, ObjectProvider<VectorStore> vectorStoreProvider) {
        this.properties = properties;
        this.vectorStoreProvider = vectorStoreProvider;
    }

    public String retrieve(String title, String content) {
        String text = ((title == null ? "" : title) + "\n" + (content == null ? "" : content)).toLowerCase(Locale.ROOT);
        if (!StringUtils.hasText(text)) {
            return "";
        }
        String vectorKnowledge = retrieveFromRedisStack(text);
        if (StringUtils.hasText(vectorKnowledge)) {
            return vectorKnowledge;
        }
        List<String> matched = new ArrayList<>();
        for (KnowledgeEntry entry : ENTRIES) {
            if (entry.matches(text)) {
                matched.add("- " + entry.name() + ": " + entry.note());
            }
            if (matched.size() >= 3) {
                break;
            }
        }
        if (matched.isEmpty()) {
            return "";
        }
        return "Retrieved knowledge for reference only:\n" + String.join("\n", matched);
    }

    private String retrieveFromRedisStack(String query) {
        AiProperties.Rag rag = properties.getRag();
        if (rag == null || !rag.isEnabled() || !rag.getRedisStack().isEnabled()) {
            return "";
        }
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) {
            return "";
        }
        try {
            SearchRequest request = SearchRequest.builder()
                    .query(query)
                    .topK(rag.getRedisStack().getTopK())
                    .similarityThreshold(rag.getRedisStack().getSimilarityThreshold())
                    .build();
            List<Document> documents = vectorStore.similaritySearch(request);
            if (documents == null || documents.isEmpty()) {
                return "";
            }
            List<String> snippets = documents.stream()
                    .map(this::formatDocument)
                    .filter(StringUtils::hasText)
                    .limit(rag.getRedisStack().getTopK())
                    .toList();
            if (snippets.isEmpty()) {
                return "";
            }
            return "Retrieved Redis Stack knowledge for reference only. Use it only when consistent with the visible problem statement:\n"
                    + String.join("\n", snippets);
        } catch (Exception exception) {
            return "";
        }
    }

    private String formatDocument(Document document) {
        if (document == null || !StringUtils.hasText(document.getText())) {
            return "";
        }
        Object title = document.getMetadata() == null ? null : document.getMetadata().get("title");
        Object chunkIndex = document.getMetadata() == null ? null : document.getMetadata().get("chunk_index");
        String source = title == null ? "Redis Stack" : String.valueOf(title);
        String chunk = chunkIndex == null ? "" : " #" + chunkIndex;
        return "- [" + source + chunk + "] " + document.getText();
    }

    private record KnowledgeEntry(String name, List<String> keywords, String note) {
        boolean matches(String text) {
            for (String keyword : keywords) {
                if (text.contains(keyword.toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
            return false;
        }
    }
}
