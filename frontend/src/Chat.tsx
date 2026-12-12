import { useState } from "react";
import ReactMarkdown from "react-markdown";

type Msg = { role: "user" | "bot"; text: string; sources?: string[]; agents?: string[] };

export default function Chat() {
  const [msgs, setMsgs] = useState<Msg[]>([]);
  const [input, setInput] = useState("");
  const [loading, setLoading] = useState(false);

  async function send() {
    const q = input.trim();
    if (!q || loading) return;
    setInput("");
    setMsgs((m) => [...m, { role: "user", text: q }]);
    setLoading(true);
    try {
      const res = await fetch("/api/chat", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ message: q }),
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error ?? "Request failed");
      setMsgs((m) => [...m, { role: "bot", text: data.answer, sources: data.sources, agents: data.agents }]);
    } catch (e) {
      setMsgs((m) => [...m, { role: "bot", text: "⚠️ " + (e as Error).message }]);
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="chat">
      <div className="messages">
        {msgs.map((m, i) => (
          <div key={i} className={"msg " + m.role}>
            {m.role === "bot" ? <ReactMarkdown>{m.text}</ReactMarkdown> : <p>{m.text}</p>}
            {m.agents && m.agents.length > 0 && (
              <small className="meta">Agents: {m.agents.join(", ")}</small>
            )}
            {m.sources && m.sources.length > 0 && (
              <details>
                <summary>Sources ({m.sources.length})</summary>
                <ul>{m.sources.map((s) => <li key={s}>{s}</li>)}</ul>
              </details>
            )}
          </div>
        ))}
        {loading && <div className="msg bot">Agents working…</div>}
      </div>
      <div className="input">
        <input
          value={input}
          onChange={(e) => setInput(e.target.value)}
          onKeyDown={(e) => e.key === "Enter" && send()}
          placeholder="Ask about skincare…"
        />
        <button onClick={send} disabled={loading}>Send</button>
      </div>
    </div>
  );
}
