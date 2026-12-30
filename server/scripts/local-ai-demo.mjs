import http from "node:http";

// 仅供 npm run dev 本地验收：不进入生产 JAR，也不冒充真实 DeepSeek 识别质量。
export function startLocalAiDemo(port = 7399) {
    const server = http.createServer((request, response) => {
        if (request.method !== "POST" || request.url !== "/chat/completions") {
            response.writeHead(404).end();
            return;
        }
        let text = "";
        request.on("data", (chunk) => {
            text += chunk;
            if (text.length > 12_000_000) request.destroy();
        });
        request.on("end", () => {
            try {
                const payload = JSON.parse(text);
                const system = payload.messages?.[0]?.content || "";
                const user = payload.messages?.[1]?.content || "";
                let result;
                if (system.includes("cafeteria menu image")) {
                    result = {
                        dishes: ["红烧肉", "清炒时蔬", "番茄蛋汤"],
                        rawText: "本地演示 AI 识别结果（未调用真实 DeepSeek）\n红烧肉\n清炒时蔬\n番茄蛋汤"
                    };
                } else if (system.includes("student-uploaded cafeteria dish photo")) {
                    const encoded = Array.isArray(user) ? user[1]?.image_url?.url?.split(",", 2)[1] || "" : "";
                    const flagged = Buffer.from(encoded, "base64").includes("REVIEW");
                    result = {
                        decision: flagged ? "REVIEW" : "APPROVE",
                        reason: flagged ? "Local demo requires human review / 本地演示转人工" : "Local demo food photo approved / 本地演示图片通过",
                        confidence: 0.99
                    };
                } else {
                    const content = typeof user === "string" ? user : "";
                    const review = content.includes("REVIEW") || content.includes("人工");
                    result = {
                        decision: review ? "REVIEW" : "APPROVE",
                        reason: review ? "Local demo human review / 本地演示转人工" : "Local demo comment approved / 本地演示评价通过",
                        confidence: 0.99
                    };
                }
                const body = JSON.stringify({ choices: [{ message: { content: JSON.stringify(result) } }] });
                response.writeHead(200, { "Content-Type": "application/json; charset=utf-8", "Content-Length": Buffer.byteLength(body) });
                response.end(body);
            } catch {
                response.writeHead(400).end();
            }
        });
    });
    return new Promise((resolve, reject) => {
        server.once("error", reject);
        server.listen(port, "127.0.0.1", () => resolve(server));
    });
}
