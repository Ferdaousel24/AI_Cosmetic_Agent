package com.cosmetic.config;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.allminilml6v2.AllMiniLmL6V2EmbeddingModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.pgvector.PgVectorEmbeddingStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class AiConfig {

    /** ONNX Runtime, all-MiniLM-L6-v2 (384 dims), runs inside the JVM. */
    @Bean
    EmbeddingModel embeddingModel() {
        return new AllMiniLmL6V2EmbeddingModel();
    }

    @Bean
    EmbeddingStore<TextSegment> embeddingStore(
            @Value("${db.host}") String host, @Value("${db.port}") int port,
            @Value("${db.user}") String user, @Value("${db.password}") String password,
            @Value("${db.name}") String name) {
        return PgVectorEmbeddingStore.builder()
                .host(host).port(port).user(user).password(password).database(name)
                .table("chunks").dimension(384).createTable(true)
                .build();
    }

    @Bean
    ChatModel chatModel(@Value("${llm.api-key}") String apiKey,
                        @Value("${llm.base-url}") String baseUrl,
                        @Value("${llm.model}") String model) {
        return OpenAiChatModel.builder()
                .apiKey(apiKey).baseUrl(baseUrl).modelName(model)
                .temperature(0.2).timeout(Duration.ofSeconds(90))
                .build();
    }
}
