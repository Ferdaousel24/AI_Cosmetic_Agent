import json, os, time, requests
from langchain_openai import ChatOpenAI
from ragas import evaluate, EvaluationDataset
from ragas.llms import LangchainLLMWrapper
from ragas.metrics import Faithfulness, LLMContextRecall, LLMContextPrecisionWithReference
from ragas.run_config import RunConfig

API = "http://localhost:3000/api/chat"
tests = json.load(open("testset.json", encoding="utf-8"))

rows, hits = [], 0
for t in tests:
    r = requests.post(API, json={"message": t["question"]}, timeout=300).json()
    if "answer" not in r:
        print("API error:", r)
        continue
    ok = any(t["expected_source"].lower() in s.lower() for s in r["sources"])
    hits += ok
    print(("HIT  " if ok else "MISS ") + t["question"], flush=True)
    rows.append({
        "user_input": t["question"],
        "response": r["answer"],
        "retrieved_contexts": r["contexts"] or ["(no context retrieved)"],
        "reference": t["reference"],
    })
    time.sleep(8)  # stay under the free rate limit

print(f"\nSource hit rate: {hits}/{len(tests)} = {hits/len(tests):.0%}", flush=True)

judge = LangchainLLMWrapper(ChatOpenAI(
    model=os.environ.get("JUDGE_MODEL", "openai/gpt-oss-120b"),
    api_key=os.environ["GROQ_API_KEY"],
    base_url="https://api.groq.com/openai/v1",
    temperature=0,
))

result = evaluate(
    EvaluationDataset.from_list(rows),
    metrics=[Faithfulness(), LLMContextRecall(), LLMContextPrecisionWithReference()],
    llm=judge,
    run_config=RunConfig(max_workers=1, timeout=240),
)
df = result.to_pandas()
df.to_csv("ragas_results.csv", index=False)
print(df.select_dtypes("number").mean())