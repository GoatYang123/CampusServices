# Campus Services / 校园服务

一个以 **Java 17 + Spring Boot** 为后端的校园综合服务平台，提供校园论坛、点歌、网易云播放与歌词、GPA 计算、学生个人资料和管理后台。

## Use case

### 1. 学生搜索并提交歌曲

学生登录后搜索网易云歌曲、填写祝福并提交点歌，页面同步显示本学期额度、剩余次数与当前审核规则。

![学生点歌页面：搜索歌曲、填写留言并查看学期额度](docs/images/use-case-song-request.png)

### 2. 审核员试听并管理待播清单

审核员可试听、通过、拒绝、删除或恢复歌曲，查看实际审核员，并设置是否需要审核及每人每学期 1–1000 首的额度。关闭审核后，现有待审核与新投稿会直接进入待播并标记“免审核自动通过”。

![歌曲审核控制台：政策设置、审核状态与审核员信息](docs/images/use-case-song-moderation.png)

### 3. 论坛互动与媒体分享

游客可浏览公开帖子；学生可发帖、点赞、评论和转发。文本按 AI 与人工复核流程处理，图片和获权视频可上传，审核员处理待审内容，指定维护人员可置顶。图片支持预览，视频使用 Range 播放。

![校园论坛：帖子、图片预览与审核入口](docs/images/use-case-forum-media.png)

### 4. 全站播放器与同步歌词

播放器固定在页面底部，切换论坛、点歌台和 GPA 不中断。支持播放／暂停、进度拖动、官方页面入口、逐行歌词及点击歌词跳转，试听会明确标注，VIP 内容服从实际账号权限。

![全站播放器：歌曲信息、进度与同步歌词](docs/images/use-case-music-player.png)

### 5. 网易云账号二维码连接

通过网易云官方二维码连接账号，不收集网易云密码；授权 Cookie 仅保存在服务端会话的白名单字段中，播放按账号实际权限执行。

![网易云账号二维码连接页面](docs/images/use-case-netease-qr.png)

### 6. 志愿服务、顺序候补与取消规则

教师或获权学生可发布项目并管理本人名单，支持人数上限、顺序候补、空位自动转正、自定义奖励及毕业时长。正式参与每 180 天最多取消一次，候补可随时取消，过期项目置底且不可报名。

![志愿服务：项目、奖励、报名须知与候补规则](docs/images/use-case-volunteer.png)

### 7. GPA 计算、目标预测与课程保存

学生可录入考核项目、权重和成绩，查看当前成绩与目标预测。考核项目支持触屏拖拽及键盘排序，课程按学生保存。

![GPA 成绩计算器：考核项目、权重、成绩与目标预测](docs/images/use-case-gpa.png)

### 8. 个人资料与持久登录

学生可设置生日、个性签名和头像，年龄按 Asia/Shanghai 计算且资料仅本人可见。登录支持 Cloudflare Turnstile、学生注册、14 天持久会话和单账号最新会话。

![个人信息：年龄、生日、个性签名与头像设置](docs/images/use-case-profile.png)

### 9. 教师与学生权限管理

管理员可添加、删除或批量导入教师和学生，并管理论坛审核、点歌审核、视频发布、志愿任务等权限。教师默认具备审核、视频和志愿权限，支持单人及批量操作。

![教师与学生管理：名单导入、批量操作与权限管理](docs/images/use-case-admin-students.png)

### 10. 网站设置、皮肤与开放开关

管理员可编辑网站名称、公告、栏目主副标题和毕业时长，切换注册、点歌、投票与论坛开放状态。内置浅色、黑夜、圣诞、春节和春分五套皮肤及预览，支持响应式布局与减少动态效果。

![网站设置：五套皮肤、栏目标题与开放设置](docs/images/use-case-admin-settings.png)

### 11. 操作日志与完整更新记录

后台提供操作日志、用户更新说明和中文技术日志，保留完整版本历史；用户端仅展示最近一次与用户直接相关的更新。

![更新记录：用户说明、技术日志与版本历史](docs/images/use-case-admin-updates.png)

### 12. 移动端与单机 Java CLI

手机端提供三横线折叠导航、触控目标和无横向溢出的布局。`local-java/` 另提供无依赖单机演示版，支持点歌、论坛置顶、志愿报名与候补等课堂功能。

![移动端：折叠导航与响应式布局](docs/images/use-case-mobile.png)

单机版自检命令：

```sh
java -cp out CampusMelodyCli --self-test
```

本次已实际运行并通过：`SELF-TEST PASSED`。

当前版本：**1.3.6.1225V2**

线上地址：`https://example.com`

测试版地址：`https://example.com`

管理员后台地址：`https://example.com/admin.html`

本仓库是通用发行版。学校或组织的品牌、域名、备案信息、搜索站长验证文件及实际部署特权配置，均由部署方在私有仓库和生产环境中维护。

## 1. 功能概览

### 学生与访客

| 模块 | 功能 |
| --- | --- |
| 校园论坛 | 游客浏览；学生发帖、点赞、评论、转发；AI 审核与人工复核；审核员删除帖子；由私密环境配置的指定维护人员可置顶任意帖子 |
| 媒体 | 图片与授权视频上传、头像、图片预览、视频 Range 播放 |
| 校园点歌 | 网易云搜索、歌曲选择与留言、可配置审核、待播与历史、投票；每学期每人 1–1000 首可配置，2–8 月为春季学期、9 月至次年 1 月为秋季学期 |
| 音乐播放 | 全站固定播放器、逐行歌词、歌词跳转、网易云账号二维码连接 |
| 志愿服务 | 学生报名、1–10000 人容量、顺序候补与自动转正；正式参与每 180 天可取消一次，候补随时取消；过期项目灰色置底 |
| 教师管理 | 单人添加、单个删除、全选批量删除与 TXT 导入；教师密码登录，默认审核员、视频和志愿权限，可管理本人项目名单 |
| 志愿指南 | 发布区仅教师与获权学生可见；教师保留发布提示，普通学生和游客使用全宽报名指南 |
| GPA | 分项权重与成绩、目标预测、按学生保存课程；考核项目支持触屏拖拽及键盘排序并持久化 |
| 个人信息 | 查看与编辑生日、个性签名；年龄自动计算；头像设置 |
| 登录与安全 | Cloudflare Turnstile、学生注册、14 天持久登录、单账号最新会话 |
| 界面 | 全站液态玻璃、五套皮肤、中英双语、响应式布局、手机端三横线折叠导航、分段选项卡与顶部导航墨滴式过渡、四项开放开关墨滴双态动画、按钮波纹与页面过渡、减少动态效果支持 |

### 管理后台

- 点歌审核与歌曲管理移至主站点歌台，仅点歌审核员可见；支持审核、拒绝、删除、试听、播放状态、筛选、搜索及最多 100 首批量操作，后台不再提供重复入口。控制台显示实际审核员，支持免审核自动通过和每学期每人 1–1000 首额度设置。
- 学生名单添加、删除和 TXT 批量导入，自动跳过重复姓名。
- 教师名单使用紧凑单行多选布局，复选框与姓名靠左，删除按钮靠右。
- **学生多选**：批量授予或收回论坛审核员、点歌审核员、视频发布权限，或批量删除，每次最多 200 人。
- **点歌审核授权**：管理员可单独或批量授予、收回学生的点歌审核权限；教师默认具备该权限，普通学生与游客看不到主站审核入口。
- 论坛审核员管理待审帖子。
- 网站名称、公告、规则及开放开关设置；新增“Enable forum”总开关，关闭后论坛进入维护页且所有帖子读取与互动接口返回 503，重新开启恢复，历史数据不删除。
- 论坛、点歌台、志愿服务和 GPA 的主标题与副标题均可在后台独立修改，主站内嵌 GPA 与独立 gpa.html 同步显示；论坛默认标语为 Share ideas, build community! / 分享想法，共建社区！
- 超级管理员可在后台切换默认浅色、黑夜、圣诞、春节和春分皮肤，配有五张可点击的预览卡和当前皮肤下拉框；每套皮肤含完整配色与全屏 Canvas 动态背景：黑夜为星月、星云与流星，圣诞为极光、飘雪、松林与暖光，春节为烟花、福字灯笼、孔明灯与金尘，春分为柳岸、石桥、流水、花瓣与燕子；LIGHT 保留原 WebGL 极光。背景在 prefers-reduced-motion 下停在静态构图，主站与独立 GPA 页同步；三套夜色皮肤采用 background < well < surface 的三层表面，并以更清晰的边框、强调色和正文层级提升可读性（正文/表面 ≥10:1、弱文字/表面 ≥7:1、边框/表面 ≥2.3:1）v3 起非 LIGHT 皮肤的主要表面（hero、报价卡、卡片、统计卡、内容切换条、歌曲条、次按钮等）叠加液态玻璃：半透明 tint、22px backdrop-filter、1px 高光描边、内顶高光与柔和 sheen，深底 hero 与引用卡用 ink 系玻璃保住浅字对比；v4 将同款玻璃扩展到 LIGHT 和全站：所有 dialog、登录入口、管理员登录页与后台（管理页同步应用当前 siteSkin）、header 登录按钮/用户胶囊、音乐条等，LIGHT 用白边与 86% ink 玻璃。设计提示词见 `docs/skin-background-prompts.md`。
- **超级管理员**：仅私密环境配置的超级管理员可见并使用皮肤配置入口；其他管理员保持普通后台能力，服务端会拦截其皮肤变更请求。后台登录页与控制台同步应用当前网站皮肤。
- 操作日志与完整版本更新记录管理。
- `example.com` 作为正式版域名，测试期间首页仅显示“测试未结束，结束后主站将会出现在这里”，并同步当前网站皮肤与动态背景。

## 2. 技术结构

| 层 | 技术 |
| --- | --- |
| 后端 | Java 17、Spring Boot、Spring MVC、Jakarta Validation |
| 数据 | Spring JDBC、H2 文件数据库、TXT 学生名单 |
| 前端 | 原生 HTML、CSS、JavaScript，无前端框架运行时依赖 |
| 安全 | HMAC-SHA-256、CSRF、HttpOnly Cookie、Cloudflare Turnstile |
| AI 审核 | DeepSeek `deepseek-flash`，无法确定或不可用时转人工 |
| 媒体 | FFmpeg 图片压缩、FFprobe 媒体校验、视频原文件直传与 Range 播放；视频不转码，超过 100M 拒绝 |
| 构建 | Maven Wrapper，生成独立可执行 JAR |

主要目录：

```text
.
├── local-java/                 # 单机 Java CLI 演示版
└── server/                     # 多人 Web 版
    ├── pom.xml
    ├── package.json            # 本地预览启动命令
    ├── scripts/dev.mjs
    └── src/
        ├── main/java/campus/melody/
        │   ├── model/          # 数据模型
        │   ├── repository/     # JDBC 数据访问
        │   ├── service/        # 业务、AI、媒体、音乐、资料服务
        │   └── web/            # 控制器与过滤器
        ├── main/resources/
        │   ├── application.yml
        │   ├── application.properties
        │   ├── schema.sql
        │   ├── data.sql
        │   └── static/         # 页面、样式与前端脚本
        └── test/               # 单元与集成测试
```

## 3. 本地启动

### 环境要求

- JDK 17 或更高版本。
- 不需要预装 Maven，项目提供 `mvnw` / `mvnw.cmd`。
- 不需要预装数据库，首次启动自动创建 H2 数据结构。
- 图片压缩与视频校验需要 FFmpeg 和 FFprobe；视频仅校验并直接保存，不执行转码。

### 准备学生名单

`server/students.txt` 不纳入版本仓库。本地启动前创建该文件，每行一个姓名，UTF-8 编码：

```text
张三
李四
王五
```

也可以使用后台学生管理或 TXT 批量导入维护名单。

### 启动 Web 版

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

访问：

- 学生端：`http://localhost:7100/`
- 管理后台：`http://localhost:7100/admin.html`
- GPA 独立页面：`http://localhost:7100/gpa.html`

本地预览命令 `npm run dev` 会提供仅用于本机体验的管理员 `admin / admin123` 和教师密码 `local-teacher-password`。直接运行 JAR 时不再提供默认密码，必须显式设置 `CAMPUS_ADMIN_PASSWORD` 与 `CAMPUS_TEACHER_PASSWORD`；**部署前必须使用独立的私密值**。

### 可选预览命令

已安装 Node.js 时：

```bash
cd server
npm run dev -- --host 0.0.0.0 --port 7100
```

该命令仍启动同一个 Java 服务，不使用 Node 替代后端。

## 4. 测试

Windows：

```bat
cd server
mvnw.cmd clean test
```

macOS / Linux：

```bash
cd server
./mvnw clean test
```

当前包含 **53 项测试**，覆盖：

- 学生登录、注册、Turnstile 校验与私密配置。
- 点歌投票、审核与播放状态；免审核自动通过、真实审核员、学期额度边界、旧学期隔离、旧唯一约束迁移及并发限额保护。
- 论坛审核、点赞、评论、转发、审核员权限，以及测试维护账号的置顶、取消置顶、排序和普通学生越权拦截。
- 论坛总开关关闭后的维护页、帖子读取与互动接口 503、旧配置兼容，以及重新开启后的数据恢复。
- 个人信息年龄计算、生日与签名编辑。
- 歌曲与学生批量操作，以及禁止清空学生名单。
- GPA 计算、课程持久化及考核项目拖拽后的 item_order 顺序保存。
- 教师单人添加、多选删除、教师登录按钮切换和默认权限。
- 志愿项目自定义奖励、人数容量、重复报名冲突、候补自动转正、教师名单管理与 180 天取消限制。
- 教师、获权学生、普通学生和游客对应的志愿发布区与报名指南显示规则。
- 四栏目标语的后台保存、旧配置兼容、公开接口与页面显示。
- 五套皮肤的配置保存、公开 siteSkin 返回值、管理员预览卡、动态 Canvas 引擎与移动端布局。
- 页面导航、手机端折叠菜单、分段选项卡滑动指示器、备案文件、更新日志和动画资源。

单机版另提供 `java -cp out CampusMelodyCli --self-test` 隔离自检，覆盖报名、候补、取消限制、项目权限、三人置顶和 TSV 重载。

构建部署包：

```bash
./mvnw clean package
java -jar target/campus-melody.jar
```

## 5. 配置

生产环境通过服务器环境变量或 `/etc/campus-melody.env` 配置。不要把真实值写入仓库。

| 变量 | 用途 |
| --- | --- |
| `SERVER_PORT` | 服务端口，默认 `7100` |
| `CAMPUS_STUDENTS_FILE` | 学生名单路径，默认 `./students.txt` |
| `CAMPUS_DATA_DIR` | H2 与媒体数据目录，默认 `./data` |
| `CAMPUS_HASH_SECRET` | 学生哈希密钥，至少 32 字符 |
| `CAMPUS_ADMIN_USERNAME` | 管理员账号 |
| `CAMPUS_ADMIN_PASSWORD` | 管理员密码，生产必填，无默认值 |
| `CAMPUS_ADMIN_ADDITIONAL_USERNAME` | 可选第二管理员账号，仅通过服务器私密环境配置 |
| `CAMPUS_ADMIN_ADDITIONAL_PASSWORD` | 可选第二管理员密码，仅通过服务器私密环境配置 |
| `CAMPUS_SUPER_ADMIN_USERNAME` | 超级管理员账号，仅通过服务器私密环境配置，未配置时不授予超级管理员权限 |
| `CAMPUS_FORUM_PIN_OPERATORS` | 可置顶或取消置顶帖子的维护人员，逗号分隔，仅通过服务器私密环境配置 |
| `CAMPUS_VOLUNTEER_MAINTAINERS` | 可维护全部志愿项目的人员，逗号分隔，仅通过服务器私密环境配置 |
| `CAMPUS_TEACHER_PASSWORD` | 教师统一登录密码，生产必填，无默认值，通过私密环境配置 |
| `DEEPSEEK_API_KEY` | DeepSeek 私密密钥 |
| `DEEPSEEK_MODEL` | 默认 `deepseek-flash` |
| `DEEPSEEK_TIMEOUT_SECONDS` | AI 请求超时，默认 20 秒 |
| `TURNSTILE_SITE_KEY` | Cloudflare Turnstile 公开 Site key |
| `TURNSTILE_SECRET_KEY` | Turnstile 私密 Secret key |
| `TURNSTILE_EXPECTED_HOSTNAME` | 无默认值，启用时按实际部署域名配置 |
| `TURNSTILE_VALIDATE_ACTION` | 是否校验登录／注册 action |
| `NETEASE_API_ROOT` | 网易云 API 服务地址，默认本机 `7300` |
| `SESSION_COOKIE_SECURE` | HTTPS 下应为 `true` |
| `CAMPUS_MEDIA_FFMPEG_PATH` | FFmpeg 路径，默认 `ffmpeg` |
| `CAMPUS_MEDIA_FFPROBE_PATH` | FFprobe 路径，默认 `ffprobe` |

- 未配置 Turnstile 时，相关组件自动隐藏；未配置 DeepSeek 时，新文本帖子直接转人工审核，不会直接公开。管理员或教师密码为空时服务拒绝启动，生产配置不包含默认密码。

## 6. 部署

1. 执行 `./mvnw clean package`。
2. 备份当前 JAR、`students.txt`、`data/` 和私密环境文件。
3. 上传新的 `campus-melody.jar`，并核对 SHA-256。
4. 配置上述环境变量，安装 FFmpeg / FFprobe（如需图片或视频媒体功能）。
5. 使用 systemd 启动服务，反向代理到 `127.0.0.1:7100`。
6. 配置 HTTPS、域名和防火墙，确认 `SESSION_COOKIE_SECURE=true`。
7. 验证 `/api/settings/public`、`/api/updates/latest` 和主要用户流程。

建议健康检查：

```bash
curl -fsS http://127.0.0.1:7100/api/settings/public
curl -fsS http://127.0.0.1:7100/api/updates/latest
```

部署时不应替换学生名单、数据库或私密环境文件。大视频上传还需同步调整 Nginx 请求体大小和读写超时。

## 7. 数据与隐私

- 学生姓名使用带服务端密钥的 HMAC-SHA-256，避免直接枚举常见姓名。
- 生日与个性签名仅本人读取和修改，年龄由服务端按 `Asia/Shanghai` 计算。
- Turnstile Secret key、DeepSeek API key、管理员密码、哈希密钥不得提交。
- 不提交 `students.txt`、`data/`、上传媒体、日志、临时环境文件或部署密钥。
- 持久登录令牌只保存 SHA-256 哈希，生产 Cookie 使用 Secure、HttpOnly 与 SameSite=Lax。
- 帖子删除为可审计的软删除；学生删除会清理注册、权限、登录令牌和个人资料。

## 8. 版本历史

版本历史通过提交和标签保存：

| 标签 | 日期 | 主要内容 |
| --- | --- | --- |
| `v1.3.1.1217` | 2026-12-17 | Turnstile 登录保护、AI 论坛审核、学生审核员 |
| `v1.3.3.1220` | 2026-12-20 | 媒体与头像、持久登录、网易云播放和歌词 |
| `v1.3.4.1222` | 2026-12-22 | 按钮与页面动画、减少动态效果支持；后续追加个人信息、歌曲与学生多选操作及完整 README |
| `v1.3.4.1222V2` | 2026-12-23 | 登录与注册验证恢复、投稿审核状态提示及功能切换体验修复 |
| `v1.3.4.1222V3` | 2026-12-23 | 左下角版本提醒、开发者版本帖及后台品牌与操作列优化 |
| `v1.3.5` | 2026-12-23 | 志愿服务专栏、学生报名与顺序候补、教师名单及权限、参与管理和毕业时长配置 |
| `v1.3.6` | 2026-12-24 | 外观优化：全站液态玻璃、五套可切换皮肤与动态 Canvas 背景 |
| `v1.3.6.1225V2` | 2026-12-25 | 通用开源发行版：移除学校或组织专属品牌、域名和部署资产，特权配置私有化 |

后续每个发布版本均应经过完整测试，再创建对应提交与 `v<版本号>` 标签。
`v1.3.6.1225V2`前版本已经删除，以后只会保留该版本往后的版本文件。

## 9. 单机 Java CLI 版

`local-java/` 提供课堂演示用的无依赖命令行程序，已同步以下适合单机使用的功能：

- 点歌、待播与播放历史，兼容原有 `songs.tsv` 数据格式。
- 学生发帖与公开浏览；由私密环境配置的指定维护人员可置顶或取消置顶。
- 教师或获权学生发布志愿项目，支持人数上限、顺序候补、自动转正、本人名单管理及 180 天取消限制。
- 自定义奖励、Canadian hours、毕业时长配置、过期项目置底与禁止报名。
- 独立 TSV 持久化和 `--self-test` 隔离自检。

Windows 运行 `run.bat`；macOS / Linux 执行 `chmod +x run.sh && ./run.sh`。仅要求 JDK 17+。名单、教师密码和记录均留在本机，详见 `local-java/README.md`。

它与服务端 Web 版独立，不包含网页动画、播放器、GPA、媒体上传或多人会话，不用于生产多人部署。

## 10. 参考与致谢

本项目的网易云音乐相关功能参考并使用了 [NeteaseCloudMusicApi](https://github.com/laoshuikaixue/NeteaseCloudMusicApi)，用于对接音乐搜索、播放、歌词及账号授权等接口。感谢该项目作者及贡献者。

本项目的部分设计与方法应用仅参考了 [VoiceHub](https://github.com/laoshuikaixue/VoiceHub)（[GPL-3.0 许可证](https://github.com/laoshuikaixue/VoiceHub?tab=GPL-3.0-1-ov-file)），未直接复制、集成或使用其源代码。感谢该项目作者及贡献者。

本项目的顶部导航与开放开关过渡参考了 [xiaxia-motion-library](https://github.com/xiaxia-motion/xiaxia-motion-library) 的「墨滴相连」拉伸、拖尾和回弹方式。仅在原有导航指示器与原生开关上通过 DOM、CSS 和 Web Animations 重绘过渡，未嵌入其 Canvas 导航组件、图标布局或 `XiaxiaNav` 运行时。


## 11. 许可证与音乐服务说明

### 网易云音乐调用与下架承诺

本项目不以盈利为目的，也不以破坏网易云音乐正常商业运营为目的。

网易云音乐相关功能仅使用官方元数据、播放地址、歌词及二维码授权接口，实际播放服从当前账号的版权和会员权限。项目不提供第三方解灰、VIP 绕过、音频下载或缓存，也不收集网易云账号密码。

非营利声明不代表本项目已获得相关音乐版权授权。若网易云音乐或相关权利方提出合法异议，我们将在核实后下架或停止相关功能。


本项目基于 MIT 许可证开源，详见 `LICENSE` 文件。
