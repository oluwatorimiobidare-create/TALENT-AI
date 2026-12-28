const http = require("http");
const { chat, streamChat } = require("./brain");
const PORT = 8788;
const HOST = "127.0.0.1";
let history = [];

function sendEvent(res, value) {
  res.write("data: " + JSON.stringify(value) + "\n\n");
}

async function readMessage(req) {
  let body = "";
  for await (const chunk of req) {
    body += chunk;
    if (body.length > 20000) throw new Error("Request too large");
  }
  const input = JSON.parse(body);
  const message = String(input.message || "").trim();
  if (!message || message.length > 8000) throw new Error("Invalid message");
  return message;
}

const server = http.createServer(async (req, res) => {
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  res.setHeader("Cache-Control", "no-cache, no-transform");
  res.setHeader("Access-Control-Allow-Origin", "*");
  res.setHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
  res.setHeader("Access-Control-Allow-Headers", "Content-Type");

  if (req.method === "OPTIONS") { res.writeHead(204); return res.end(); }

  if (req.method === "GET" && req.url === "/health") {
    return res.end(JSON.stringify({
      app: "TALENT 2.0", status: "online", brain: "connected",
      provider: process.env.AI_PROVIDER || "gemini", memory: "active",
      streaming: "active", rememberedMessages: history.length
    }));
  }

  if (req.method === "POST" && req.url === "/reset") {
    history = [];
    return res.end(JSON.stringify({ success: true, message: "Conversation memory cleared." }));
  }

  if (req.method === "POST" && req.url === "/chat") {
    try {
      const message = await readMessage(req);
      const reply = await chat(message, history.slice());
      history.push({ role: "user", parts: [{ text: message }] },
                   { role: "model", parts: [{ text: reply }] });
      history = history.slice(-20);
      console.log("TALENT memory:", history.length, "messages");
      return res.end(JSON.stringify({ reply, memory: "active" }));
    } catch (error) {
      console.error("TALENT chat error:", error.message);
      res.writeHead(error.message === "Invalid message" ? 400 : 502);
      return res.end(JSON.stringify({ error: error.message || "TALENT could not respond." }));
    }
  }

  if (req.method === "POST" && req.url === "/chat/stream") {
    try {
      const message = await readMessage(req);
      res.writeHead(200, {
        "Content-Type": "text/event-stream; charset=utf-8",
        "Cache-Control": "no-cache, no-transform",
        "Connection": "keep-alive",
        "X-Accel-Buffering": "no",
        "Access-Control-Allow-Origin": "*"
      });
      if (typeof res.flushHeaders === "function") res.flushHeaders();
      const reply = await streamChat(message, history.slice(), piece => {
        if (!res.destroyed) sendEvent(res, { text: piece });
      });
      history.push({ role: "user", parts: [{ text: message }] },
                   { role: "model", parts: [{ text: reply }] });
      history = history.slice(-20);
      console.log("TALENT streamed reply; memory:", history.length, "messages");
      if (!res.destroyed) sendEvent(res, { done: true, memory: "active" });
      return res.end();
    } catch (error) {
      console.error("TALENT stream error:", error.message);
      if (!res.headersSent) {
        res.writeHead(502, { "Content-Type": "application/json; charset=utf-8" });
        return res.end(JSON.stringify({ error: error.message || "Streaming failed." }));
      }
      if (!res.destroyed) sendEvent(res, { error: error.message || "Streaming failed." });
      return res.end();
    }
  }

  res.writeHead(404);
  return res.end(JSON.stringify({ error: "Not found" }));
});

server.listen(PORT, HOST, () => {
  console.log("TALENT 2.0 STREAMING BRAIN ONLINE");
  console.log(`Address: http://${HOST}:${PORT}`);
});
