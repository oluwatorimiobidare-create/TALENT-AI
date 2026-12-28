const MODEL = process.env.GEMINI_MODEL || "gemini-3.5-flash-lite";
const SYSTEM_PROMPT = `You are TALENT, a helpful personal AI assistant. Be friendly, intelligent and conversational. Your greeting is Sup' Blud. Be concise when appropriate and explain technical tasks clearly. Use conversation history to understand follow-up questions. Never claim to have performed an action you did not perform. Ask for confirmation before sensitive phone actions. For phone actions you cannot actually perform, explain the limitation and give safe steps.`;

function makeContents(message, history) {
  return [...history, { role: "user", parts: [{ text: message }] }];
}

async function requestGemini(message, history, streaming, onText) {
  const key = process.env.GEMINI_API_KEY;
  if (!key) throw new Error("Gemini API key is not configured.");
  const endpoint = streaming ? "streamGenerateContent?alt=sse" : "generateContent";
  const response = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/${MODEL}:${endpoint}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": key },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: SYSTEM_PROMPT }] },
        contents: makeContents(message, history),
        generationConfig: { temperature: 0.7 }
      }),
      signal: AbortSignal.timeout(60000)
    }
  );

  if (!response.ok) {
    const detail = await response.text();
    throw new Error(`Gemini HTTP ${response.status}: ${detail.slice(0, 400)}`);
  }

  if (!streaming) {
    const data = await response.json();
    const answer = (data.candidates?.[0]?.content?.parts || [])
      .map(part => part.text || "").join("").trim();
    if (!answer) throw new Error("Gemini returned an empty response.");
    return answer;
  }

  if (!response.body) throw new Error("Gemini streaming response is unavailable.");
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let answer = "";

  function parseEvent(eventText) {
    const data = eventText.split(/\r?\n/)
      .filter(line => line.startsWith("data:"))
      .map(line => line.slice(5).trim()).join("\n");
    if (!data || data === "[DONE]") return;
    const packet = JSON.parse(data);
    const parts = packet.candidates?.[0]?.content?.parts || [];
    const piece = parts.map(part => part.text || "").join("");
    if (piece) {
      answer += piece;
      onText(piece);
    }
  }

  try {
    while (true) {
      const chunk = await reader.read();
      if (chunk.done) break;
      buffer += decoder.decode(chunk.value, { stream: true });
      let match;
      while ((match = /\r?\n\r?\n/.exec(buffer)) !== null) {
        const eventText = buffer.slice(0, match.index);
        buffer = buffer.slice(match.index + match[0].length);
        if (eventText.trim()) parseEvent(eventText);
      }
    }
    buffer += decoder.decode();
    if (buffer.trim()) parseEvent(buffer);
  } finally {
    reader.releaseLock();
  }

  if (!answer.trim()) throw new Error("Gemini returned an empty streaming response.");
  return answer.trim();
}

async function chat(message, history = []) {
  return requestGemini(message, history, false, () => {});
}

async function streamChat(message, history = [], onText = () => {}) {
  return requestGemini(message, history, true, onText);
}

module.exports = { chat, streamChat };
