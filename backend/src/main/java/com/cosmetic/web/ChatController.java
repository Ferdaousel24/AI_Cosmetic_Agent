package com.cosmetic.web;

import com.cosmetic.agent.AgentName;
import com.cosmetic.agent.Orchestrator;
import com.cosmetic.ingest.IngestionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ChatController {

    public record ChatRequest(String message) {
    }

    public record ChatResponse(String answer, List<String> sources, List<String> contexts, List<AgentName> agents) {
    }

    private final Orchestrator orchestrator;
    private final IngestionService ingestion;

    public ChatController(Orchestrator orchestrator, IngestionService ingestion) {
        this.orchestrator = orchestrator;
        this.ingestion = ingestion;
    }

    @PostMapping("/chat")
    public ResponseEntity<?> chat(@RequestBody ChatRequest req) {
        if (req.message() == null || req.message().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "message is empty"));
        }
        try {
            var a = orchestrator.ask(req.message());
            return ResponseEntity.ok(new ChatResponse(a.answer(), a.sources(), a.contexts(), a.agentsUsed()));
        } catch (Exception e) {
            return ResponseEntity.status(502).body(Map.of("error", "LLM call failed: " + e.getMessage()));
        }
    }

    /** Re-index the data folder: clears the table, then ingests again. */
    @PostMapping("/admin/ingest")
    public Map<String, Object> reingest(
            @org.springframework.beans.factory.annotation.Value("${rag.data-dir}") String dir)
            throws IOException {
        ingestion.clear();
        return Map.of("files", ingestion.ingest(Path.of(dir)));
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }
}
