# 星声校园点歌系统（Java 版）

基于你提供的 Campus Melody Link 核心使用流程，独立实现的 Java 版本。这里的“点歌”是提交**歌曲名称、歌手和留言**，不是上传音频文件。

包含两个可独立使用的版本：

| 版本 | 目录 | 适用场景 | 存储方式 |
| --- | --- | --- | --- |
| 本地 Java 程序版 | `local-java/` | 课堂演示、单机运行、课程作业 | TXT 名单 + TSV 点歌记录 |
| 多人服务器 Web 版 | `server/` | 手机/电脑浏览器、校园局域网或公网服务器 | TXT 名单 + H2 数据库 |

## 一、已实现功能

### 学生端

- 学生姓名登录，只有 TXT 名单内的姓名可以登录。
- 姓名经过 NFKC 规范化后，以 SHA-256 / HMAC-SHA-256 生成哈希标识。
- 每位学生只能提交一首歌曲；退出、重启、换浏览器仍受限制。
- 提交歌曲名称、歌手、留言或祝福。
- 点歌须经管理员审核通过，才会出现在公开待播清单中。
- 查看公告、点歌规则、待播清单和播放历史。
- 每首待播歌曲每人可投一票，再次点击可取消。
- 公共列表对学生姓名进行脱敏展示。
- 响应式页面，手机和电脑均可使用。

### 管理端

- 管理员账号密码登录。
- 搜索、筛选点歌记录，查看完整学生姓名和留言。
- 审核通过或拒绝点歌，标记已播放、恢复待播放、删除记录。
- 单个添加或删除学生，并同步更新 `students.txt`。
- 上传 UTF-8 TXT 批量添加学生，自动跳过已有及文件内重复姓名。
- 修改公告和点歌规则。
- 全局开放或关闭点歌、投票。
- 查看最近 100 条操作日志。

### 多人并发与数据安全

- “一人一次”由数据库 `student_hash UNIQUE` 唯一约束强制执行，不依赖浏览器缓存。
- 投票由 `(song_id, student_hash)` 联合主键防重复。
- 使用服务端 `HttpSession`，登录时更换 Session。
- 写操作需要 CSRF Token；Session Cookie 默认 `HttpOnly`、`SameSite=Strict`。
- 数据库记录持久化，服务重启不会丢失。
- 服务器版默认使用 HMAC-SHA-256 和独立密钥，避免直接枚举常见姓名哈希。

> 注意：按需求，当前学生端只有姓名、没有密码，因此只能验证“姓名在名单内”，不能证明操作者就是该学生本人。若用于严格身份认证场景，应继续接入学校统一身份认证、微信身份或独立验证码。

## 二、本地 Java 程序版

### 环境

安装 JDK 17 或更高版本，无需 Maven、数据库或其他依赖。

### 运行

Windows：双击 `run.bat`，或在该目录执行：

```bat
run.bat
```

macOS / Linux：

```bash
chmod +x run.sh
./run.sh
```

首次编译后进入姓名登录界面。示例名单中的 `张三`、`李四`、`王五` 等可以登录。

自定义名单和数据文件：

```bash
java -cp out CampusMelodyCli --students=/path/students.txt --data=/path/songs.tsv
```

### 本地版功能

1. 提交点歌。
2. 查看待播清单。
3. 查看播放历史。
4. 修改播放状态（用于本地管理演示）。
5. 退出学生登录。

点歌记录保存在 `local-java/data/songs.tsv`，文本字段使用 Base64 包装，避免制表符和换行破坏记录。删除该文件会清空本地记录，请先备份。

## 三、多人服务器 Web 版：本地启动

### 1. 环境

- JDK 17+。
- 不需要预装 Maven：项目内的 `mvnw` / `mvnw.cmd` 会下载 Maven。
- 不需要安装数据库：H2 数据库文件由程序自动创建。

### 2. 修改名单

编辑 `server/students.txt`，每行一个学生姓名，使用 UTF-8 编码：

```text
张三
李四
王五
```

空行和以 `#` 开头的行会忽略。名单文件修改后，程序会在下一次访问时自动重新加载。规范化后重复的姓名应在名单中去除。

也可以在管理后台的“学生管理”中直接增删学生，或上传 TXT 批量添加。批量导入会跳过已有姓名和文件内重复姓名，保留其他新姓名；单个文件最大 1 MB、最多 5,000 行。

### 3. 启动

Windows：

```bat
cd server
mvnw.cmd spring-boot:run
```

macOS / Linux：

```bash
cd server
chmod +x mvnw
./mvnw spring-boot:run
```

浏览器访问：

- 学生端：`http://localhost:7100/`
- 管理端：`http://localhost:7100/admin.html`

本地默认管理员：`admin` / `admin123`。**部署到服务器前必须修改。**

也可以构建可独立运行的 JAR：

```bash
./mvnw clean package
java -jar target/campus-melody.jar
```

Windows 使用 `mvnw.cmd clean package`。

### 4. 可选预览启动器

已安装 Node.js 时，可使用：

```bash
npm run dev -- --host 0.0.0.0 --port 7100
```

该命令先构建 JAR，再启动同一个 Java 服务，并非另写一套 Node 后端。

## 四、部署到服务器

### 方案 A：直接部署 JAR

1. 在服务器安装 JDK 17+，开放安全组/防火墙中的 TCP `7100` 端口。
2. 上传 `server/target/campus-melody.jar` 和 `students.txt`。
3. 准备持久化目录并设置环境变量：

```bash
mkdir -p /opt/campus-melody/data
cp campus-melody.jar /opt/campus-melody/
cp students.txt /opt/campus-melody/
cd /opt/campus-melody

export CAMPUS_ADMIN_USERNAME=admin
export CAMPUS_ADMIN_PASSWORD='替换为足够长的随机密码'
export CAMPUS_STUDENTS_FILE=/opt/campus-melody/students.txt
export CAMPUS_DATA_DIR=/opt/campus-melody/data
export SERVER_PORT=7100
export SERVER_ADDRESS=0.0.0.0

java -jar campus-melody.jar
```

建议使用 `systemd` 或 Supervisor 守护进程，并配置日志轮转。学生名单、数据库和 `data/hash-secret.key` 都应定期备份。

### 方案 B：Docker Compose（推荐）

服务器安装 Docker 与 Docker Compose 后：

```bash
cd server
export CAMPUS_ADMIN_PASSWORD='替换为足够长的随机密码'
docker compose up --build -d
```

访问 `http://服务器IP:7100/`。Compose 使用命名卷 `campus-data` 保存数据库与哈希密钥，并只读挂载 `students.txt`。

查看日志：

```bash
docker compose logs -f
```

停止服务（数据卷默认保留）：

```bash
docker compose down
```

不要使用 `docker compose down -v`，除非已经备份并确定要删除全部点歌数据。

### 环境变量

| 变量 | 默认值 | 用途 |
| --- | --- | --- |
| `SERVER_PORT` | `7100` | 服务监听端口 |
| `SERVER_ADDRESS` | `0.0.0.0` | 监听地址，允许多机访问 |
| `CAMPUS_STUDENTS_FILE` | `./students.txt` | UTF-8 学生名单路径 |
| `CAMPUS_DATA_DIR` | `./data` | 数据库与自动密钥目录 |
| `CAMPUS_ADMIN_USERNAME` | `admin` | 管理员账号 |
| `CAMPUS_ADMIN_PASSWORD` | `admin123` | 管理员密码，生产必须修改 |
| `CAMPUS_HASH_SECRET` | 空 | 可选，至少 32 字符的 HMAC 密钥 |
| `SESSION_COOKIE_SECURE` | `false` | HTTPS 部署时设为 `true` |
| `CAMPUS_DB_PASSWORD` | 空 | 嵌入式 H2 数据库密码 |

未设置 `CAMPUS_HASH_SECRET` 时，程序会在数据目录自动生成随机 `hash-secret.key`。无论使用哪种方式，**密钥生成后必须保持不变并妥善备份**。更换密钥会改变所有学生哈希，使已有点歌和投票记录无法与新登录会话对应。

### HTTPS 与 Nginx

`deploy/nginx.conf.example` 提供了反向代理示例：

1. 将域名、证书路径改为实际值。
2. Nginx 将 HTTPS 请求转发到 `127.0.0.1:7100`。
3. 设置 `SESSION_COOKIE_SECURE=true` 并重启 Java 服务。
4. 服务器防火墙只需公开 `80/443`，不要再向公网暴露 `7100`。

## 五、数据与规则说明

- H2 文件数据库位于 `data/campus-melody.mv.db`。
- 当前限制是“每名学生整个数据周期内一首”，不是“每天一首”。
- 管理员删除某条点歌后，对应唯一约束随之删除，该学生可以重新点歌。
- 标记已播放不会释放点歌次数。
- 当前版本适合一个 Java 服务实例同时处理多名用户；不要让多个实例同时写同一个 H2 文件。若要多实例水平扩展，应改用 MySQL/PostgreSQL，并保留现有唯一约束。
- 备份时同时保存数据库、名单和哈希密钥；不要只备份程序 JAR。

## 六、测试

服务器版包含单元测试和集成测试，覆盖：

- 名单外学生拒绝登录。
- 一人仅可提交一次，退出再登录仍不可重复。
- 投票与取消投票。
- 学生无法访问管理接口。
- 点歌审核前、拒绝后不公开展示，审核通过后进入待播清单。
- TXT 批量添加、已有及文件内重复姓名跳过、异常导入不产生部分写入。
- 写操作的 CSRF 校验。
- 12 个线程同时用同一学生哈希提交，数据库仍只产生一条记录。

执行：

```bash
./mvnw test
```

Windows：

```bat
mvnw.cmd test
```

## 七、主要目录

```text
校园点歌系统/
├── local-java/
│   ├── src/CampusMelodyCli.java   # 本地控制台完整程序
│   ├── students.txt               # 本地版名单
│   ├── run.bat / run.sh
├── server/
│   ├── src/main/java/campus/melody/
│   │   ├── service/               # 登录、哈希、点歌、投票业务
│   │   ├── repository/            # JDBC 数据访问
│   │   └── web/                   # REST API、会话与 CSRF
│   ├── src/main/resources/
│   │   ├── schema.sql             # 唯一约束与数据表
│   │   └── static/                # 学生端、后台、CSS、JS
│   ├── src/test/                  # 自动化测试
│   ├── Dockerfile
│   ├── docker-compose.yml
│   └── deploy/nginx.conf.example
└── README.md
```

功能参考： [gwjcfls/Campus-Melody-Link](https://github.com/gwjcfls/Campus-Melody-Link)。本项目为 Java 独立实现，并非将原 PHP 项目逐行翻译。
