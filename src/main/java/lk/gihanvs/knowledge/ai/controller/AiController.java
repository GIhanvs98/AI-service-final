package lk.gihanvs.knowledge.ai.controller;

import jakarta.validation.Valid;
import lk.gihanvs.knowledge.ai.dto.request.IngestChunkRequest;
import lk.gihanvs.knowledge.ai.dto.request.QueryRequest;
import lk.gihanvs.knowledge.ai.dto.response.ApiResponse;
import lk.gihanvs.knowledge.ai.dto.response.QueryResponse;
import lk.gihanvs.knowledge.ai.dto.response.SimilarChunkResponse;
import lk.gihanvs.knowledge.ai.entity.ToolCallLog;
import lk.gihanvs.knowledge.ai.service.AgenticToolService;
import lk.gihanvs.knowledge.ai.service.AiService;
import lk.gihanvs.knowledge.ai.service.VectorStoreService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;

/**
 * REST controller for semantic embeddings ingestion, hybrid similarity search,
 * contextual RAG queries (blocking & streamed), and agentic tool audit logs.
 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    private final AiService aiService;
    private final VectorStoreService vectorStoreService;
    private final AgenticToolService agenticToolService;

    public AiController(
            AiService aiService,
            VectorStoreService vectorStoreService,
            AgenticToolService agenticToolService
    ) {
        this.aiService = aiService;
        this.vectorStoreService = vectorStoreService;
        this.agenticToolService = agenticToolService;
    }

    @PostMapping("/ingest")
    public ResponseEntity<ApiResponse<Void>> ingestChunk(@Valid @RequestBody IngestChunkRequest request) {
        vectorStoreService.ingest(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Chunk successfully embedded and stored", null));
    }

    @PostMapping("/query")
    public ResponseEntity<ApiResponse<QueryResponse>> queryKnowledge(@Valid @RequestBody QueryRequest request) {
        QueryResponse response = aiService.queryKnowledge(request);
        return ResponseEntity.ok(ApiResponse.success("Query processed successfully", response));
    }

    @PostMapping(value = "/query/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamQueryKnowledge(@Valid @RequestBody QueryRequest request) {
        SseEmitter emitter = new SseEmitter(60_000L);
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                QueryResponse response = aiService.queryKnowledge(request);
                String[] tokens = response.answer().split("(?<=\\s)");
                for (String token : tokens) {
                    emitter.send(SseEmitter.event().name("token").data(token));
                    Thread.sleep(15);
                }
                emitter.send(SseEmitter.event().name("complete").data(response));
                emitter.complete();
            } catch (IOException | InterruptedException e) {
                emitter.completeWithError(e);
            }
        });
        return emitter;
    }

    @GetMapping("/tools/logs")
    public ResponseEntity<ApiResponse<List<ToolCallLog>>> getRecentToolLogs() {
        return ResponseEntity.ok(ApiResponse.success(agenticToolService.getRecentToolCalls()));
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<SimilarChunkResponse>>> searchSimilar(
            @RequestParam("q") String query,
            @RequestParam(value = "topK", defaultValue = "5") int topK,
            @RequestParam(value = "minScore", defaultValue = "0.1") double minScore
    ) {
        List<SimilarChunkResponse> results = vectorStoreService.search(query, topK, minScore);
        return ResponseEntity.ok(ApiResponse.success(results));
    }

    @DeleteMapping("/documents/{documentId}")
    public ResponseEntity<ApiResponse<Void>> deleteDocumentVectors(@PathVariable UUID documentId) {
        vectorStoreService.deleteByDocumentId(documentId);
        return ResponseEntity.ok(ApiResponse.success("Document vectors deleted", null));
    }
}
