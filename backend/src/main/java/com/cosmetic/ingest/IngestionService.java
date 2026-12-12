package com.cosmetic.ingest;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.parser.apache.pdfbox.ApachePdfBoxDocumentParser;
import dev.langchain4j.data.document.loader.FileSystemDocumentLoader;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.EmbeddingStoreIngestor;
import org.jsoup.Jsoup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Reads data/<folder>/* (PDF via PDFBox, HTML via jsoup, txt/md/json/csv as
 * text), chunks, embeds, stores.
 */
@Component
public class IngestionService implements ApplicationRunner {

    public static final List<String> FOLDERS = List.of("ingredients", "scientific_articles", "skin_types",
            "skincare_routines");
    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final EmbeddingStore<TextSegment> store;
    private final EmbeddingModel embeddingModel;
    private final JdbcTemplate jdbc;
    private final String dataDir;
    private final boolean ingestOnStart;
    private final int chunkSize, chunkOverlap;

    public IngestionService(EmbeddingStore<TextSegment> store, EmbeddingModel embeddingModel, JdbcTemplate jdbc,
            @Value("${rag.data-dir}") String dataDir,
            @Value("${rag.ingest-on-start}") boolean ingestOnStart,
            @Value("${rag.chunk-size}") int chunkSize,
            @Value("${rag.chunk-overlap}") int chunkOverlap) {
        this.store = store;
        this.embeddingModel = embeddingModel;
        this.jdbc = jdbc;
        this.dataDir = dataDir;
        this.ingestOnStart = ingestOnStart;
        this.chunkSize = chunkSize;
        this.chunkOverlap = chunkOverlap;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (!ingestOnStart)
            return;
        Integer count = jdbc.queryForObject("select count(*) from chunks", Integer.class);
        if (count != null && count > 0) {
            log.info("Table 'chunks' already has {} rows, skipping ingestion (POST /api/admin/ingest to redo).", count);
            return;
        }
        ingest(Path.of(dataDir));
    }

    public int ingest(Path root) throws IOException {
        DocumentSplitter splitter = DocumentSplitters.recursive(chunkSize, chunkOverlap);
        EmbeddingStoreIngestor ingestor = EmbeddingStoreIngestor.builder()
                .documentSplitter(splitter).embeddingModel(embeddingModel).embeddingStore(store).build();
        int files = 0;
        for (String folder : FOLDERS) {
            Path dir = root.resolve(folder);
            if (!Files.isDirectory(dir)) {
                log.warn("Missing folder {}", dir);
                continue;
            }
            try (var stream = Files.walk(dir)) {
                for (Path f : stream.filter(Files::isRegularFile).sorted().toList()) {
                    try {
                        Document doc = load(f);
                        if (doc == null) {
                            log.warn("Skipped (unsupported or empty): {}/{}", folder, f.getFileName());
                            continue;
                        }
                        doc.metadata().put("source_type", folder);
                        doc.metadata().put("file", f.getFileName().toString());
                        ingestor.ingest(doc);
                        files++;
                        log.info("Ingested {}/{}", folder, f.getFileName());
                    } catch (Exception e) {
                        log.warn("Skipped {}/{}: {}", folder, f.getFileName(), e.getMessage());
                    }
                }
            }
        }
        log.info("Ingestion done: {} files", files);
        return files;
    }

    private Document load(Path f) throws IOException {
        String n = f.getFileName().toString().toLowerCase();
        String text;
        if (n.endsWith(".pdf")) {
            return FileSystemDocumentLoader.loadDocument(f, new ApachePdfBoxDocumentParser());
        } else if (n.endsWith(".html") || n.endsWith(".htm")) {
            text = Jsoup.parse(f.toFile()).text();
        } else if (n.endsWith(".txt") || n.endsWith(".md") || n.endsWith(".json") || n.endsWith(".csv")) {
            text = Files.readString(f);
        } else {
            return null;
        }
        return text.isBlank() ? null : Document.from(text);
    }

    public void clear() {
        jdbc.update("delete from chunks");
    }
}
