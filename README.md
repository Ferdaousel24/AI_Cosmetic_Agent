# Cosmetic AI Assistant

Multi-agent RAG chatbot: Spring Boot + LangChain4j + PostgreSQL/pgvector + React.

## Run (Docker)
1. Copy your raw files into `data/ingredients`, `data/scientific_articles`, `data/skin_types`, `data/skincare_routines`
   (PDF, HTML, TXT, MD, JSON, CSV).
2. `cp .env.example .env` and set `LLM_API_KEY` (and base URL / model if not OpenAI).
3. `docker compose up --build`
4. Open http://localhost:3000. The first start indexes `data/` automatically (watch `docker compose logs -f backend`).

Re-index after adding files: `curl -X POST http://localhost:3000/api/admin/ingest`

## Run without Docker for the backend/frontend
```
docker compose up db
cd backend && LLM_API_KEY=... mvn spring-boot:run      # needs Java 17 or more
cd frontend && npm install && npm run dev               # http://localhost:5173
```

## Tests
- Backend (needs Docker): `cd backend && mvn verify`   (class `RetrievalIT`, Testcontainers + pgvector)
- Frontend: `cd frontend && npm test`

## Architecture
```
React -> nginx -> Spring Boot
  Orchestrator (team_supervisor): Router LLM picks 1-3 agents -> run in parallel
    IngredientAgent  (filter source_type=ingredients)
    SkinTypeAgent    (filter source_type=skin_types)
    RoutineAgent     (filter source_type=skincare_routines)
    ResearchAgent    (filter source_type=scientific_articles)
  WriterAgent -> structured answer + sources
Embeddings: all-MiniLM-L6-v2 (ONNX Runtime, in-JVM) -> pgvector (table `chunks`)
```
Note: all-MiniLM-L6-v2 is English-only. For French/Arabic content use a multilingual embedding model (384 dims).
The ONNX reranker is optional: see `backend/optional/RerankerConfig.java.txt`.
