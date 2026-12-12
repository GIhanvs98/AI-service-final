package lk.gihanvs.knowledge.ai.service;

import lk.gihanvs.knowledge.ai.dto.response.SimilarChunkResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Lightweight client for Google Gemini REST API (gemini-2.5-flash)
 * to synthesize grounded answers from retrieved RAG document chunks.
 */
@Service
public class GeminiClientService {

    private static final Logger log = LoggerFactory.getLogger(GeminiClientService.class);

    private final RestClient restClient;
    private final String apiKey;
    private final String model;

    public GeminiClientService(
            @Value("${app.ai.gemini.api-key:}") String apiKey,
            @Value("${app.ai.gemini.model:gemini-3.5-flash-lite}") String model
    ) {
        this.apiKey = apiKey;
        this.model = model;
        this.restClient = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com/v1beta")
                .build();
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    @SuppressWarnings("unchecked")
    public String generateGroundedAnswer(String query, List<SimilarChunkResponse> citations) {
        if (!isConfigured()) {
            return null;
        }

        StringBuilder contextBuilder = new StringBuilder();
        for (int i = 0; i < citations.size(); i++) {
            SimilarChunkResponse c = citations.get(i);
            String title = c.documentTitle() != null ? c.documentTitle() : "Document";
            contextBuilder.append(String.format("[%d] Source: %s (Chunk #%d)\n%s\n\n",
                    i + 1, title, c.chunkIndex() + 1, c.content().trim()));
        }

        String prompt = """
                You are an AI-Powered Enterprise Knowledge Assistant.
                Answer the user's question directly, concisely, and accurately using ONLY the provided context passages.
                Format your answer cleanly with bullet points and bold key figures, dates, or policy rules where helpful.
                Cite only the supporting source numbers (e.g., [1], [2]) inline.
                If the context does not contain enough information, state clearly: "I could not find sufficient information in your organisational knowledge base to answer this question."
                
                Context Passages:
                %s
                
                User Question: %s
                """.formatted(contextBuilder.toString(), query);

        Map<String, Object> body = Map.of(
                "contents", List.of(
                        Map.of("parts", List.of(Map.of("text", prompt)))
                )
        );

        try {
            Map<String, Object> response = restClient.post()
                    .uri("/models/{model}:generateContent?key={key}", model, apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);

            if (response != null && response.containsKey("candidates")) {
                List<Map<String, Object>> candidates = (List<Map<String, Object>>) response.get("candidates");
                if (!candidates.isEmpty()) {
                    Map<String, Object> content = (Map<String, Object>) candidates.get(0).get("content");
                    List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
                    if (!parts.isEmpty()) {
                        return (String) parts.get(0).get("text");
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Gemini API call failed, falling back to extractive response: {}", e.getMessage());
        }
        return null;
    }
}
