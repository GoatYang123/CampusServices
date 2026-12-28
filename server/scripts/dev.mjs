import { spawn, spawnSync } from "node:child_process";
import { existsSync, readdirSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const projectDir = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const args = process.argv.slice(2);
function argument(name, fallback) {
    const index = args.indexOf(name);
    if (index >= 0 && args[index + 1]) return args[index + 1];
    const inline = args.find((arg) => arg.startsWith(`${name}=`));
    return inline ? inline.slice(name.length + 1) : fallback;
}
const port = argument("--port", process.env.PORT || "7100");
const host = argument("--host", "0.0.0.0");
const env = { ...process.env, SERVER_PORT: port, SERVER_ADDRESS: host };
// 仅本地预览提供体验管理员姓名和教师密码；生产必须显式配置白名单与私密教师密码。
env.CAMPUS_ADMIN_NAMES ||= "admin";
env.CAMPUS_TEACHER_PASSWORD ||= "local-teacher-password";
env.CAMPUS_TEACHER_PASSWORD_FILE ||= "target/local-teacher-password";
env.CAMPUS_FORUM_PIN_OPERATORS ||= "张三,李四";
env.CAMPUS_VOLUNTEER_MAINTAINERS ||= "张三";

if (!env.JAVA_HOME) {
    const localJdkRoot = resolve(projectDir, "../.tools/jdk");
    if (existsSync(localJdkRoot)) {
        const jdk = readdirSync(localJdkRoot).find((name) => name.startsWith("jdk-"));
        if (jdk) env.JAVA_HOME = join(localJdkRoot, jdk);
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
    process.exit(build.status || 1);
}

const child = spawn(javaBin, ["-jar", "target/campus-melody.jar", `--server.port=${port}`, `--server.address=${host}`], {
    cwd: projectDir,
    env,
    stdio: "inherit"
});
for (const signal of ["SIGINT", "SIGTERM"]) {
    process.on(signal, () => child.kill(signal));
}
child.on("exit", (code, signal) => process.exit(code ?? (signal ? 0 : 1)));
child.on("error", (error) => {
    console.error("无法启动 Java，请安装 JDK 17+：", error.message);
    process.exit(1);
});
