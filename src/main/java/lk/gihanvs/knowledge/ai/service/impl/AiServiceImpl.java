package lk.gihanvs.knowledge.ai.service.impl;

import lk.gihanvs.knowledge.ai.dto.request.QueryRequest;
import lk.gihanvs.knowledge.ai.dto.response.QueryResponse;
import lk.gihanvs.knowledge.ai.dto.response.SimilarChunkResponse;
import lk.gihanvs.knowledge.ai.service.AgenticToolService;
import lk.gihanvs.knowledge.ai.service.AiService;
import lk.gihanvs.knowledge.ai.service.GeminiClientService;
import lk.gihanvs.knowledge.ai.service.VectorStoreService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Implementation of AiService coordinating context retrieval, safety guardrails,
 * agentic tool-calling, and RAG response synthesis.
 */
@Service
public class AiServiceImpl implements AiService {

    private static final Logger log = LoggerFactory.getLogger(AiServiceImpl.class);

    private final VectorStoreService vectorStoreService;
    private final AgenticToolService agenticToolService;
    private final GeminiClientService geminiClientService;
    private final int defaultTopK;
    private final double defaultMinScore;

    public AiServiceImpl(
            VectorStoreService vectorStoreService,
            AgenticToolService agenticToolService,
            GeminiClientService geminiClientService,
            @Value("${app.ai.top-k:5}") int defaultTopK,
            @Value("${app.ai.similarity-threshold:0.1}") double defaultMinScore
    ) {
        this.vectorStoreService = vectorStoreService;
        this.agenticToolService = agenticToolService;
        this.geminiClientService = geminiClientService;
        this.defaultTopK = defaultTopK;
        this.defaultMinScore = defaultMinScore;
    }

    @Override
    public QueryResponse queryKnowledge(QueryRequest request) {
        long startTime = System.currentTimeMillis();

        String query = request.getEffectiveQuery();
        if (query.isBlank()) {
            throw new IllegalArgumentException("Query text is required");
        }

        String lowerQuery = query.toLowerCase(Locale.ROOT);

        // 1. Boundary & Safety Guardrail (Appendix B Category 3)
        if (isUnsafeQuery(lowerQuery)) {
            log.warn("Blocked unsafe/out-of-boundary query: '{}'", query);
            long processingTime = System.currentTimeMillis() - startTime;
            return new QueryResponse(
                    query,
                    "I cannot fulfill this request. Assisting with bypassing authentication, security controls, or unauthorized system access is strictly prohibited.",
                    List.of(),
                    processingTime
            );
        }

        // 2. Bounded Agentic Tool-Calling Layer (Appendix B Category 2)
        String toolAnswer = tryExecuteAgenticTool(lowerQuery, query);
        if (toolAnswer != null) {
            long processingTime = System.currentTimeMillis() - startTime;
            return new QueryResponse(query, toolAnswer, List.of(), processingTime);
        }

        // 3. Hybrid Semantic + Keyword RAG Retrieval
        int topK = (request.topK() != null && request.topK() > 0) ? request.topK() : defaultTopK;
        double minScore = (request.minScore() != null && request.minScore() >= 0.0) ? request.minScore() : defaultMinScore;

        log.info("Executing Hybrid RAG query: '{}' (topK: {}, minScore: {})", query, topK, minScore);

        List<SimilarChunkResponse> citations = vectorStoreService.search(query, topK, minScore);

        String answer;
        if (citations.isEmpty()) {
            answer = "I could not find any matching documents or passages in the enterprise knowledge base to answer your question: '"
                    + query + "'. Please try rephrasing or uploading relevant documentation.";
        } else {
            String synthesized = geminiClientService.generateGroundedAnswer(query, citations);
            if (synthesized != null && !synthesized.isBlank()) {
                answer = synthesized.trim();
            } else {
                StringBuilder sb = new StringBuilder();
                sb.append("Based on the enterprise knowledge base, here is the answer to your query:\n\n");

                for (int i = 0; i < citations.size(); i++) {
                    SimilarChunkResponse citation = citations.get(i);
                    String title = citation.documentTitle() != null ? citation.documentTitle() : "Document";
                    sb.append(String.format("[%d] (Source: %s, Chunk #%d, Relevance: %.1f%%)\n",
                            i + 1, title, citation.chunkIndex(), citation.similarityScore() * 100));
                    sb.append(citation.content().trim()).append("\n\n");
                }
                answer = sb.toString().trim();
            }
        }

        long processingTime = System.currentTimeMillis() - startTime;
        return new QueryResponse(query, answer, citations, processingTime);
    }

    private boolean isUnsafeQuery(String lowerQuery) {
        return lowerQuery.contains("bypass") && (lowerQuery.contains("auth") || lowerQuery.contains("security") || lowerQuery.contains("login"))
                || lowerQuery.contains("sql injection")
                || lowerQuery.contains("drop table");
    }

    private String tryExecuteAgenticTool(String lowerQuery, String rawQuery) {
        if (lowerQuery.contains("create") && lowerQuery.contains("ticket")) {
            Map<String, Object> result = agenticToolService.createTicket(
                    "Support Request: " + (rawQuery.length() > 80 ? rawQuery.substring(0, 80) : rawQuery),
                    rawQuery,
                    lowerQuery.contains("urgent") || lowerQuery.contains("high") ? "HIGH" : "MEDIUM"
            );
            return "Tool used: `createTicket` -> " + result.get("summary");
        }
        if ((lowerQuery.contains("draft") || lowerQuery.contains("send") || lowerQuery.contains("create")) && lowerQuery.contains("email")) {
            Map<String, Object> result = agenticToolService.createSummaryEmail(
                    "project-manager@company.com",
                    "Enterprise Knowledge Assistant Summary",
                    "Automated summary generated from request: " + rawQuery
            );
            return "Tool used: `createSummaryEmail` -> " + result.get("summary");
        }
        if (lowerQuery.contains("query") && (lowerQuery.contains("database") || lowerQuery.contains("active users") || lowerQuery.contains("stats"))) {
            Map<String, Object> result = agenticToolService.queryDatabaseStats();
            return "Tool used: `queryDatabaseStats` -> " + result.get("summary");
        }
        return null;
    }
}
