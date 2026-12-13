import { createServer } from "node:http"

let svar = 0
createServer((req, res) => {
  let kropp = ""
  req.on("data", (d) => (kropp += d))
  req.on("end", () => {
    if (req.url === "/api/tags") {
      res.writeHead(200, { "Content-Type": "application/json" })
      return res.end(JSON.stringify({ models: [{ name: "test:latest" }] }))
    }
    if (req.url !== "/api/chat") {
      res.writeHead(404)
      return res.end()
    }
    const notater = kropp.includes("You keep the notes")
    const tekst = notater
      ? "## Tidslinje\n- Du kom til øya og møtte Mira\n## Personer\n- Mira: vokter fyret\n## Steder og ting\n- Fyret: stengt\n## Åpne tråder\n- Hvem tente lyset?"
      : `Mira åpner døra og ser på deg. Svar ${++svar}.`
    res.writeHead(200, { "Content-Type": "application/x-ndjson" })
    const biter = tekst.match(/[\s\S]{1,12}/g)
    for (const b of biter) res.write(JSON.stringify({ message: { role: "assistant", content: b }, done: false }) + "\n")
    res.end(JSON.stringify({ message: { role: "assistant", content: "" }, done: true }) + "\n")
  })
}).listen(11434, "0.0.0.0")
