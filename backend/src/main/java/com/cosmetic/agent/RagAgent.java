package com.cosmetic.agent;

import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.rag.content.Content;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.query.Query;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A specialist agent: retrieves from ONE data folder, then extracts facts using
 * only that context.
 */
public class RagAgent {

    public record Result(String notes, Set<String> sources, List<String> contexts, boolean foundContext) {
    }

    private final String folder;
    private final String systemPrompt;
    private final ChatModel model;
    private final ContentRetriever retriever;

    public RagAgent(String folder, String systemPrompt, ChatModel model, ContentRetriever retriever) {
        this.folder = folder;
        this.systemPrompt = systemPrompt;
        this.model = model;
        this.retriever = retriever;
    }

    public Result run(String question) {
        List<Content> hits = retriever.retrieve(Query.from(question));
        if (hits.isEmpty()) {
            return new Result("Nothing relevant found.", Set.of(), List.of(), false);
        }
        String context = hits.stream().map(c -> {
            String file = c.textSegment().metadata().getString("file");
            return "[" + file + "]\n" + c.textSegment().text();
        }).collect(Collectors.joining("\n\n---\n\n"));

        Set<String> sources = hits.stream()
                .map(c -> folder + "/" + c.textSegment().metadata().getString("file"))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<String> contextTexts = hits.stream().map(c -> c.textSegment().text()).toList();

        String notes = model.chat(
                SystemMessage.from(systemPrompt + """

                        Use ONLY the context provided. If it is not relevant to the question,
                        answer exactly: Nothing relevant found. Mention file names in brackets.
                        """),
                UserMessage.from("Question: " + question + "\n\nContext:\n" + context)).aiMessage().text();

        boolean relevant = notes != null && !notes.toLowerCase().contains("nothing relevant found");
        return new Result(notes, relevant ? sources : Set.of(), contextTexts, relevant);
    }
}