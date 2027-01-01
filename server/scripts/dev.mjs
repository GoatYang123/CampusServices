import { spawn, spawnSync } from "node:child_process";
import { existsSync, readdirSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { startLocalAiDemo } from "./local-ai-demo.mjs";

const projectDir = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const args = process.argv.slice(2);
function argument(name, fallback) {
    const index = args.indexOf(name);
    if (index >= 0 && args[index + 1]) return args[index + 1];
    const inline = args.find((arg) => arg.startsWith(`${name}=`));
    return inline ? inline.slice(name.length + 1) : fallback;
}
const port = argument("--port", process.env.PORT || "7100");
const host = argument("--host", "127.0.0.1");
const env = { ...process.env, SERVER_PORT: port, SERVER_ADDRESS: host };
// 仅本地预览提供体验账号；生产直接运行 JAR 时必须显式配置私密密码。
env.CAMPUS_LOCAL_PREVIEW = "true";
env.SESSION_COOKIE_SECURE ||= "false";
env.CAMPUS_ADMIN_USERNAME ||= "admin";
env.CAMPUS_ADMIN_PASSWORD ||= "admin123";
env.CAMPUS_TEACHER_PASSWORD ||= "local-teacher-password";
if (!["127.0.0.1", "localhost", "::1"].includes(host)
        && (env.CAMPUS_ADMIN_PASSWORD === "admin123" || env.CAMPUS_TEACHER_PASSWORD === "local-teacher-password"
            || env.CAMPUS_ADMIN_ADDITIONAL_PASSWORD === "admin123")) {
    throw new Error("体验密码仅限本机预览。请配置独立的管理员和教师密码后再使用其他监听地址。");
}

// 没有真实密钥时，仅在本地预览进程内提供明确标识的演示图片与文本审核；菜单始终使用表格录入。
let localAiDemo = null;
if (!env.DEEPSEEK_API_KEY) {
    localAiDemo = await startLocalAiDemo(7399);
    env.DEEPSEEK_API_KEY = "local-preview-only";
    env.DEEPSEEK_BASE_URL = "http://127.0.0.1:7399";
    env.DEEPSEEK_MODEL = "local-preview-vision";
    console.warn("本地预览使用演示图片与文本审核，不代表真实 DeepSeek 审核质量；菜单不使用 OCR，生产 JAR 不会启用演示服务。");
}

if (!env.JAVA_HOME) {
    const localJdkRoot = resolve(projectDir, "../.tools/jdk");
    if (existsSync(localJdkRoot)) {
        const jdk = readdirSync(localJdkRoot).find((name) => name.startsWith("jdk-"));
        if (jdk) env.JAVA_HOME = join(localJdkRoot, jdk);
    }
}
const localFfmpegRoot = resolve(projectDir, "../.tools/ffmpeg");
if (existsSync(localFfmpegRoot)) {
    const distribution = readdirSync(localFfmpegRoot)[0];
    const executableSuffix = process.platform === "win32" ? ".exe" : "";
    if (distribution) {
        env.CAMPUS_MEDIA_FFMPEG_PATH ||= join(localFfmpegRoot, distribution, "bin", `ffmpeg${executableSuffix}`);
        env.CAMPUS_MEDIA_FFPROBE_PATH ||= join(localFfmpegRoot, distribution, "bin", `ffprobe${executableSuffix}`);
    }
}
const javaBin = env.JAVA_HOME
    ? join(env.JAVA_HOME, "bin", process.platform === "win32" ? "java.exe" : "java")
    : "java";
const wrapper = join(projectDir, process.platform === "win32" ? "mvnw.cmd" : "mvnw");
const build = spawnSync(wrapper, ["-q", "-DskipTests", "package"], {
    cwd: projectDir,
    env,
    stdio: "inherit",
    shell: process.platform === "win32"
});
if (build.error || build.status !== 0) {
    console.error("项目构建失败。请安装 JDK 17+，或检查 Maven 下载网络。", build.error || "");
    localAiDemo?.close();
    process.exit(build.status || 1);
}

const child = spawn(javaBin, ["-jar", "target/campus-melody.jar", `--server.port=${port}`, `--server.address=${host}`], {
    cwd: projectDir,
    env,
    stdio: "inherit"
});
for (const signal of ["SIGINT", "SIGTERM"]) {
    process.on(signal, () => {
        localAiDemo?.close();
        child.kill(signal);
    });
}
child.on("exit", (code, signal) => {
    localAiDemo?.close();
    process.exit(code ?? (signal ? 0 : 1));
});
child.on("error", (error) => {
    console.error("无法启动 Java，请安装 JDK 17+：", error.message);
    localAiDemo?.close();
    process.exit(1);
});
