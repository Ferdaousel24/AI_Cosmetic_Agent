package com.cosmetic;

import com.cosmetic.ingest.IngestionService;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.rag.query.Query;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.filter.MetadataFilterBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"rag.ingest-on-start=false", "llm.api-key=dummy"})
@Testcontainers
class RetrievalIT {

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres"));

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("db.host", pg::getHost);
        r.add("db.port", pg::getFirstMappedPort);
        r.add("db.name", pg::getDatabaseName);
        r.add("db.user", pg::getUsername);
        r.add("db.password", pg::getPassword);
    }

    @Autowired IngestionService ingestion;
    @Autowired EmbeddingStore<TextSegment> store;
    @Autowired EmbeddingModel embedding;

    @Test
    void retrievesIngestedIngredientChunk() throws Exception {
        ingestion.ingest(Path.of("src/test/resources/data"));
        var retriever = EmbeddingStoreContentRetriever.builder()
                .embeddingStore(store).embeddingModel(embedding).maxResults(3)
                .filter(MetadataFilterBuilder.metadataKey("source_type").isEqualTo("ingredients")).build();
        var hits = retriever.retrieve(Query.from("Is retinol safe in pregnancy?"));
        assertThat(hits).isNotEmpty();
        assertThat(hits.get(0).textSegment().metadata().getString("file")).isEqualTo("retinol.txt");
    }
}
