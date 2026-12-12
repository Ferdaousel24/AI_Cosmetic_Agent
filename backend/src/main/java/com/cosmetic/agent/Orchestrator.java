package com.cosmetic.agent;

import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.filter.MetadataFilterBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * team_supervisor: decides which agents to call, runs them in parallel, then
 * hands notes to the writer.
 */
@Service
public class Orchestrator {

    private static final Logger log = LoggerFactory.getLogger(Orchestrator.class);

    public record Answer(String answer, List<String> sources, List<String> contexts, List<AgentName> agentsUsed) {
    }

    private final ChatModel model;
    private final Router router;
    private final Map<AgentName, RagAgent> agents = new EnumMap<>(AgentName.class);

    private static final String WRITER_PROMPT = """
            You are the writer of a cosmetic / skincare assistant.
            Write the final answer in the SAME LANGUAGE as the user's question.
            Every factual statement must come from the notes. Do not add advice, numbers or claims from your own knowledge.
            If a section has nothing in the notes, write "Not covered in my sources." for it.
            Use this structure (markdown):
            **Summary**
            **Details**
            **Recommendations** (only what the notes recommend)
            **Warnings** (only warnings found in the notes; you may add one sentence advising a dermatologist or doctor for medical conditions, pregnancy or breastfeeding)
            **References** (the source file names that appear in the notes)
            """;

    public Orchestrator(ChatModel model, EmbeddingStore<TextSegment> store, EmbeddingModel embedding,
            @Value("${rag.max-results}") int maxResults,
            @Value("${rag.min-score}") double minScore) {
        this.model = model;
        this.router = AiServices.builder(Router.class).chatModel(model).build();

        agents.put(AgentName.INGREDIENT, agent("ingredients",
                "You are a cosmetic ingredient expert (function, benefits, side effects, compatibility).",
                store, embedding, maxResults, minScore));
        agents.put(AgentName.SKIN_TYPE, agent("skin_types",
                "You are an expert on skin types and their specific needs.",
                store, embedding, maxResults, minScore));
        agents.put(AgentName.ROUTINE, agent("skincare_routines",
                "You are an expert in skincare routines (AM/PM steps and their order).",
                store, embedding, maxResults, minScore));
        agents.put(AgentName.RESEARCH, agent("scientific_articles",
                "You extract evidence-based findings from scientific articles.",
                store, embedding, maxResults, minScore));
    }

    private RagAgent agent(String folder, String prompt, EmbeddingStore<TextSegment> store,
            EmbeddingModel embedding, int maxResults, double minScore) {
        ContentRetriever retriever = EmbeddingStoreContentRetriever.builder()
                .embeddingStore(store).embeddingModel(embedding)
                .maxResults(maxResults).minScore(minScore)
                .filter(MetadataFilterBuilder.metadataKey("source_type").isEqualTo(folder))
                .build();
        return new RagAgent(folder, prompt, model, retriever);
    }

    public Answer ask(String question) {
        // 1. decision-making
        List<AgentName> chosen;
        try {
            Plan plan = router.route(question);
            chosen = (plan == null || plan.agents() == null || plan.agents().isEmpty())
                    ? List.of(AgentName.values())
                    : plan.agents().stream().distinct().limit(3).toList();
        } catch (Exception e) {
            log.warn("Router failed, using all agents", e);
            chosen = List.of(AgentName.values());
        }
        log.info("Supervisor chose {}", chosen);

        // 2. coordination: specialist agents run in parallel
        Map<AgentName, CompletableFuture<RagAgent.Result>> futures = new EnumMap<>(AgentName.class);
        for (AgentName name : chosen) {
            futures.put(name, CompletableFuture.supplyAsync(() -> agents.get(name).run(question)));
        }
        Set<String> sources = new LinkedHashSet<>();
        List<String> contexts = new ArrayList<>();
        StringBuilder notes = new StringBuilder();
        futures.forEach((name, f) -> {
            RagAgent.Result r = f.join();
            notes.append("## ").append(name).append("\n").append(r.notes()).append("\n\n");
            sources.addAll(r.sources());
            contexts.addAll(r.contexts());
        });

        // 3. writer
        String answer = model.chat(
                SystemMessage.from(WRITER_PROMPT),
                UserMessage.from("Question: " + question + "\n\nNotes:\n" + notes)).aiMessage().text();

        return new Answer(answer, new ArrayList<>(sources), contexts, chosen);
    }
}
