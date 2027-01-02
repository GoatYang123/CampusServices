# Campus Services / 校园服务

[**v1.3.8**](https://github.com/GoatYang123/CampusServices/releases/tag/v1.3.8) · 2027-01-01 · 完善了登录和注册，优化了论坛的显示界面

Campus Services 是基于 Java 17 和 Spring Boot 的双语校园服务平台。学生可以在主页查看今日菜单、待播清单和志愿项目，进入论坛分享近况，也可以保存课程和成绩。


![主页上方的导航、校园数据和服务入口](docs/images/use-case-home.jpg)

## 使用示例

以下为通用版当前界面的实际页面（保持 1.3.8 版本基线）。名单来自测试资源，帖子、菜单和志愿项目为演示内容。播放器使用本地模拟数据和静音样本，画面不含真实登录二维码或账号凭证。发帖与登录／注册均通过弹窗打开，弹窗统一隐藏原生滚动条轨道（保留滚轮、触摸和键盘滚动），长弹窗关闭按钮吸顶跟随。

### 注册和登录

新同学注册时填写姓名、生日和两遍密码。密码长度为 8–128 个字符，不能全为空格。已经在名单内的学生无需重复注册。尚未设置密码时，可以先留空登录。

![未设置密码时，导航下方提供可点击的提醒](docs/images/use-case-password-banner.jpg)

点击“您未设置密码，点击去设置”，或从头像菜单选择“设置密码”。保存后提示消失，此后重新登录需要密码。要更改密码，从同一菜单选择“修改密码”并输入当前密码。独立 GPA 页面遵循相同规则。

| 新学生注册 | 在册学生补设密码 |
| --- | --- |
| ![注册表单](docs/images/use-case-register.jpg) | ![设置密码弹窗](docs/images/use-case-password.jpg) |

### 论坛信息流

每张帖子卡片集中显示作者、发布时间、正文和互动数。长文可以展开和收起，点赞、评论和转发位于卡片底部。访客可阅读公开帖，登录后可参与互动。

![春分主题中的长帖、折叠帖及互动操作](docs/images/use-case-forum-spring.jpg)

### 手机端

| 主页 | 论坛 | 播放器 |
| --- | --- | --- |
| ![375px 手机主页](docs/images/use-case-mobile-home.jpg) | ![展开长帖](docs/images/use-case-mobile.jpg) | ![深色播放器与同步面板](docs/images/use-case-mobile-player.jpg) |

### 校园服务

<details>
<summary>查看每周菜单与三餐</summary>

选择周次和日期后，学生可查看三餐，打开菜品图集并参与评价。

![按周选择日期和查看菜品](docs/images/use-case-cafeteria-weekly.jpg)

</details>

<details>
<summary>搜索、点歌与播放</summary>

学生可搜索歌曲、填写祝福，查看本学期剩余额度和审核规则。审核员可以试听并管理待播清单。

![学生点歌与演示搜索结果](docs/images/use-case-song-request.jpg)

底部播放器支持暂停、拖动进度和逐行跳转，切换栏目时保留播放状态。账号授权通过官方二维码完成，凭证只保存在服务端会话的白名单字段内。

![试听示例与逐行定位](docs/images/use-case-music-player.jpg)

</details>

<details>
<summary>志愿服务、成绩和个人资料</summary>

学生在报名前可以查看名额、候补顺序和取消规则。

![志愿报名指南](docs/images/use-case-volunteer.jpg)

按课程录入考核项目、权重和成绩，查看目标预测。

![GPA 计算器](docs/images/use-case-gpa.jpg)

从头像菜单打开个人信息，可编辑生日和个性签名。

![个人资料编辑](docs/images/use-case-profile.jpg)

</details>

<details>
<summary>管理端的名单、菜单、皮肤与更新记录</summary>

在学生管理中导入名单、批量操作或单独分配权限。

![学生管理与批量操作](docs/images/use-case-admin-students.jpg)

按周编辑三餐，支持逐行增删和整周保存。

![每周菜单录入表](docs/images/use-case-admin-cafeteria.jpg)

设置站点名称、栏目开放状态和标语。只有明确配置的超级管理员可切换皮肤。

![网站设置与五套皮肤](docs/images/use-case-admin-settings.jpg)

用户更新说明与技术记录分开保存。学生端仅展示最近一次用户更新。

![版本 1.3.8 的发布记录](docs/images/use-case-admin-updates.jpg)

</details>

## 1. 功能概览

### 学生与访客

| 模块 | 功能 |
| --- | --- |
| 主页欢迎页 | 默认进入独立 Home，提供实时校园数据、五栏服务索引与校园线稿插画；五套主题配色一键切换，支持移动端和减少动态效果 |
| 校园论坛 | 横线分隔的信息流、长帖折叠与互动计数，登录后通过「发帖」弹窗发布。游客浏览，学生发帖、点赞、评论、转发；AI 审核与人工复核；审核员删除帖子；由私密环境配置的指定维护人员可置顶任意帖子 |
| 媒体 | 图片与授权视频上传、头像、图片预览、视频 Range 播放 |
| 食堂每周菜品 | 后台按周通过表格录入每天早餐、午餐和晚餐，学生端按周、日期和餐段查看；旧菜品默认归入午餐，保留旧每日菜单兼容读取、学生实拍、图集和单层评价；图片 AI 审核；预设评价词直接发布，普通评论仅检查政治敏感和色情，其他反馈放行，必要时由学生审核员兜底；快捷评价词 TXT 导入 |
| 校园点歌 | 网易云搜索、歌曲选择与留言、可配置审核、待播与历史、投票；每学期每人 1–1000 首可配置，2–8 月为春季学期、9 月至次年 1 月为秋季学期 |
| 音乐播放 | 全站固定播放器、逐行歌词、歌词跳转、网易云账号二维码连接 |
| 志愿服务 | 学生报名、1–10000 人容量、顺序候补与自动转正；正式参与每 180 天可取消一次，候补随时取消；过期项目灰色置底 |
| 教师管理 | 单人添加、单个删除、全选批量删除与 TXT 导入；教师密码登录，默认审核员、视频和志愿权限，可管理本人项目名单 |
| 志愿指南 | 发布区仅教师与获权学生可见；教师保留发布提示，普通学生和游客使用全宽报名指南 |
| GPA | 分项权重与成绩、目标预测、按学生保存课程；考核项目支持触屏拖拽及键盘排序并持久化 |
| 个人信息 | 查看与编辑生日、个性签名；年龄自动计算；头像设置 |
| 登录与安全 | 注册必填密码、名单内未设密码的学生可先登录再补设、头像菜单修改密码、Cloudflare Turnstile、14 天持久登录、单账号最新会话 |
| 界面 | Linear 风格简洁界面、五套单色主色主题（浅色、黑夜、圣诞、春节、春分），不使用渐变、卡片套卡片或 emoji 图标；弹窗隐藏原生滚动条并配吸顶 SVG 关闭按钮；中英双语、响应式布局、手机端三横线折叠导航、分段选项卡滑动指示器、五栏目独立下架与开放设置、减少动态效果支持 |

### 管理后台

- 点歌审核与歌曲管理移至主站点歌台，仅点歌审核员可见；支持审核、拒绝、删除、试听、播放状态、筛选、搜索及最多 100 首批量操作，后台不再提供重复入口。控制台显示实际审核员，支持免审核自动通过和每学期每人 1–1000 首额度设置。
- 学生名单添加、删除和 TXT 批量导入，自动跳过重复姓名。
- 教师名单使用紧凑单行多选布局，复选框与姓名靠左，删除按钮靠右。
- **学生多选**：批量授予或收回论坛审核员、点歌审核员、视频发布权限，或批量删除，每次最多 200 人。
- **点歌审核授权**：管理员可单独或批量授予、收回学生的点歌审核权限；教师默认具备该权限，普通学生与游客看不到主站审核入口。
- 论坛审核员管理待审帖子，同一权限用于食堂图片与评价人工审核。
- 后台按周使用表格录入、增删和保存七天三餐，自动对齐周一，支持上一周／下一周；每天按早餐、午餐、晚餐分组，不再上传菜单图片或调用 AI OCR。减少菜品前会提示相关图片和评价一并删除；快捷评价词支持 UTF-8 TXT 导入、去重与停用。
- 网站名称、公告、规则及开放设置；论坛、点歌台、志愿服务、食堂和 GPA 均可独立下架／恢复，下架后导航与主页入口隐藏，相关接口返回维护状态，Home 保留且不删除历史数据。
- 论坛、点歌台、志愿服务和 GPA 的主标题与副标题均可在后台独立修改，主站内嵌 GPA 与独立 gpa.html 同步显示；论坛默认标语为 Share ideas, build community! / 分享想法，共建社区！
- 超级管理员可在后台切换默认浅色（LIGHT）、黑夜（DARK）、圣诞（CHRISTMAS）、春节（SPRING_FESTIVAL）和春分（SPRING_EQUINOX）五套主题配色，配有五张可点击的色板预览卡和当前皮肤下拉框。每套主题使用一个主色与中性色，主站、独立 GPA 与后台同步切换，`prefers-reduced-motion` 下关闭过渡动画。
- **超级管理员**：仅私密环境配置的超级管理员可见并使用皮肤配置入口；其他管理员保持普通后台能力，服务端会拦截其皮肤变更请求。后台登录页与控制台同步应用当前网站皮肤。
- 操作日志与完整版本更新记录管理。
- `example.com` 作为正式版域名，测试期间首页仅显示“测试未结束，结束后主站将会出现在这里”，并同步当前网站皮肤配色。

## 2. 技术结构

| 层 | 技术 |
| --- | --- |
| 后端 | Java 17、Spring Boot、Spring MVC、Jakarta Validation |
| 数据 | Spring JDBC、H2 文件数据库、TXT 学生名单 |
| 前端 | 原生 HTML、CSS、JavaScript，无前端框架运行时依赖 |
| 安全 | PBKDF2-HMAC-SHA256 学生密码校验、HMAC-SHA-256、CSRF、HttpOnly Cookie、Cloudflare Turnstile |
| AI 审核 | DeepSeek `deepseek-flash` 文本审核与 OpenAI 兼容学生图片审核；菜单使用表格录入，不使用 OCR；不确定、拒绝或不可用时转人工 |
| 媒体 | FFmpeg 图片压缩、FFprobe 媒体校验、视频原文件直传与 Range 播放；视频不转码，超过 100M 拒绝 |
| 构建 | Maven Wrapper，生成独立可执行 JAR |

主要目录：

```text
.
├── docs/images/                # 通用界面实拍
├── local-java/                 # 单机 Java CLI 演示版
└── server/                     # 多人 Web 版
    ├── mvnw / mvnw.cmd         # Maven Wrapper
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

在 `server/` 下运行 `npm run dev` 可进行本机演示。测试名单可从 `src/test/resources/students.txt` 复制到 `students.txt`。请保留原始测试文件，仅使用副本试注册。

使用下列 Maven Wrapper 命令或直接运行 JAR 前，须设置 `CAMPUS_ADMIN_USERNAME`、`CAMPUS_ADMIN_PASSWORD`、`CAMPUS_TEACHER_PASSWORD`。本机 HTTP 调试可在当前进程设置 `SESSION_COOKIE_SECURE=false`。HTTPS 环境保留默认值 `true`。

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

本地预览命令 `npm run dev` 会提供仅用于本机体验的管理员 `admin / admin123` 和教师密码 `local-teacher-password`。直接运行 JAR 时拒绝使用上述体验密码。预览账号不会自动获得超级管理员、论坛置顶或志愿维护权限。

### 可选预览命令

已安装 Node.js 时：

```bash
cd server
npm run dev -- --port 7100
```

该命令仍启动同一个 Java 服务，不使用 Node 替代后端。未配置 `DEEPSEEK_API_KEY` 时，仅本地预览启动器会提供明确标识的演示图片与文本审核；菜单始终通过表格录入，不调用 OCR。生产 JAR 不启用演示服务，配置真实密钥后自动改用真实接口。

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

当前包含 **68 项测试**，覆盖以下场景。

- 学生注册密码校验、名单内免密登录、首次设密与修改密码、会话轮换、教师身份隔离、Turnstile 校验和未配置特权时的行为。
- 点歌投票、审核与播放状态；免审核自动通过、真实审核员、学期额度边界、旧学期隔离、旧唯一约束迁移及并发限额保护。
- 论坛审核、点赞、评论、转发、审核员权限，以及测试维护账号的置顶、取消置顶、排序和普通学生越权拦截。
- 每周菜单表格保存、七天日期校验、非周一与缺天拦截、三餐分组、旧菜品默认午餐、原菜品 ID 与图片评价关联保留、旧每日接口兼容、OCR 移除，以及图片 AI 通过与人工复核、单层评价无回复、预设评价词直发、普通评论宽松放行与人工兜底、评价词导入去重及游客／普通学生越权拦截。
- 五个栏目分别下架／恢复、导航与主页入口隐藏、相关接口 503、Home 保留、旧配置兼容及恢复后的数据保留。
- 个人信息年龄计算、生日与签名编辑。
- 歌曲与学生批量操作，以及禁止清空学生名单。
- GPA 计算、课程持久化及考核项目拖拽后的 item_order 顺序保存。
- 教师单人添加、多选删除、教师登录按钮切换和默认权限。
- 志愿项目自定义奖励、人数容量、重复报名冲突、候补自动转正、教师名单管理与 180 天取消限制。
- 教师、获权学生、普通学生和游客对应的志愿发布区与报名指南显示规则。
- 四栏目标语的后台保存、旧配置兼容、公开接口与页面显示。
- 五套皮肤的配置保存、公开 siteSkin 返回值、管理员预览卡、动态 Canvas 引擎与移动端布局。
- 页面导航、手机端折叠菜单、分段选项卡滑动指示器、更新日志和动画资源。
- 默认主页、五套自研动态背景、实时公开数据、登录后返回主页及减少动态效果支持。

单机版另提供 `java -cp out CampusMelodyCli --self-test` 隔离自检，覆盖报名、候补、取消限制、项目权限、三人置顶和 TSV 重载。

构建部署包：

```bash
./mvnw clean package
java -jar target/campus-melody.jar
```

## 5. 配置

生产环境通过部署方私密环境变量配置。不要把真实值、服务器路径或私密配置文件写入仓库。

| 变量 | 用途 |
| --- | --- |
| `SERVER_PORT` | 服务端口，默认 `7100` |
| `CAMPUS_STUDENTS_FILE` | 学生名单路径，默认 `./students.txt`。开放注册时文件所在目录必须可写 |
| `CAMPUS_DATA_DIR` | 保存 H2 数据库（含学生密码校验记录）与媒体，默认 `./data` |
| `CAMPUS_HASH_SECRET` | 学生身份哈希密钥。显式设置时至少 32 个字符，未设置时在数据目录内生成。升级时保留原值 |
| `CAMPUS_ADMIN_USERNAME` | 主管理员账号，必填，无默认值 |
| `CAMPUS_ADMIN_PASSWORD` | 管理员密码，生产必填，无默认值 |
| `CAMPUS_ADMIN_ADDITIONAL_USERNAME` | 可选第二管理员账号，仅通过服务器私密环境配置 |
| `CAMPUS_ADMIN_ADDITIONAL_PASSWORD` | 可选第二管理员密码，仅通过服务器私密环境配置 |
| `CAMPUS_SUPER_ADMIN_USERNAME` | 超级管理员账号，仅通过服务器私密环境配置，未配置时不授予超级管理员权限 |
| `CAMPUS_FORUM_PIN_OPERATORS` | 可置顶或取消置顶帖子的维护人员，逗号分隔，仅通过服务器私密环境配置 |
| `CAMPUS_VOLUNTEER_MAINTAINERS` | 可维护全部志愿项目的人员，逗号分隔，仅通过服务器私密环境配置 |
| `CAMPUS_TEACHER_PASSWORD` | 教师统一登录密码，生产必填，无默认值，通过私密环境配置 |
| `DEEPSEEK_API_KEY` | DeepSeek 私密密钥 |
| `DEEPSEEK_MODEL` | 默认 `deepseek-flash` |
| `DEEPSEEK_VISION_MODEL` | 学生菜品图片审核视觉模型，默认沿用 `DEEPSEEK_MODEL`；生产须使用实际支持图片输入的模型，不用于菜单录入 |
| `DEEPSEEK_TIMEOUT_SECONDS` | AI 请求超时，默认 20 秒 |
| `TURNSTILE_SITE_KEY` | Cloudflare Turnstile 公开 Site key |
| `TURNSTILE_SECRET_KEY` | Turnstile 私密 Secret key |
| `TURNSTILE_EXPECTED_HOSTNAME` | 无默认值，启用时按实际部署域名配置 |
| `TURNSTILE_VALIDATE_ACTION` | 是否校验登录／注册 action |
| `NETEASE_API_ROOT` | 网易云 API 服务地址，默认本机 `7300` |
| `SESSION_COOKIE_SECURE` | 会话及持久登录 Cookie 默认仅限 HTTPS。本机 HTTP 预览可设为 `false` |
| `CAMPUS_MEDIA_FFMPEG_PATH` | FFmpeg 路径，默认 `ffmpeg` |
| `CAMPUS_MEDIA_FFPROBE_PATH` | FFprobe 路径，默认 `ffprobe` |

- 未配置 Turnstile 时，相关组件自动隐藏；未配置 DeepSeek 时，新文本帖子直接转人工审核，不会直接公开。管理员或教师密码为空时服务拒绝启动，生产配置不包含默认密码。

## 6. 使用方自行部署

本节供使用方在自己的环境中安装，仓库发布不执行以下操作。

使用 `server/docker-compose.yml` 的用户请注意，1.3.8 改为挂载整个 `server/roster/` 目录，让程序可以原子替换名单文件。首次使用前将名单放到 `server/roster/students.txt`，并确保容器运行用户可写该目录。旧版用户应先备份，再复制现有 `server/students.txt` 到新位置，保留原有数据卷和密钥。直接运行 JAR 的默认名单路径不变。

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

- 名单中的姓名用于登录，学生身份索引使用带服务端密钥的 HMAC-SHA-256。学生密码使用每人独立的随机盐和 PBKDF2-HMAC-SHA256（600,000 次迭代），只存校验记录，不写入 TXT 名单。
- 名单内尚未设密的账号仅凭姓名即可登录。首次设置密码前不能单凭姓名确认本人身份，请在受控环境中安排首次登录并提醒学生尽早设密。
- 生日与个性签名仅本人读取和修改，年龄由服务端按 `Asia/Shanghai` 计算。
- Turnstile Secret key、DeepSeek API key、管理员密码、哈希密钥不得提交。
- 不提交 `students.txt`、`data/`、上传媒体、日志、临时环境文件或部署密钥；不包含学校品牌、真实域名、备案、私有 IP、个人联系方式、服务器路径或本机路径。
- 持久登录令牌只保存 SHA-256 哈希，生产 Cookie 使用 Secure、HttpOnly 与 SameSite=Lax。
- 帖子删除为可审计的软删除；学生删除会清理密码记录、注册、权限、登录令牌和个人资料。

## 8. 版本历史

公开发行版本从 `v1.3.6.1225V2` 起保留。每个版本均有同名标签和 GitHub Release。

| 版本 | 日期 | 更新内容 |
| --- | --- | --- |
| [v1.3.8](https://github.com/GoatYang123/CampusServices/releases/tag/v1.3.8) | 2027-01-01 | 完善了登录和注册，优化了论坛的显示界面 |
| [v1.3.7](https://github.com/GoatYang123/CampusServices/releases/tag/v1.3.7) | 2026-12-30 | 增加每周三餐、菜品图集与评价，默认打开主页 |
| [v1.3.6.1225V2](https://github.com/GoatYang123/CampusServices/releases/tag/v1.3.6.1225V2) | 2026-12-25 | 发布通用版校园服务 |

当前 `main` 分支在 1.3.8 功能基线上同步了 Linear 界面体系（弹窗发帖与统一登录弹窗、五套单色主题）、后台学生表列宽修复和弹窗滚动条／吸顶关闭优化，版本号仍为 1.3.8；既有 `v1.3.8` 标签与 GitHub Release 仍指向正式发行提交，未移动或覆盖。

## 9. 单机 Java CLI 版

`local-java/` 提供课堂演示用的无依赖命令行程序，已同步以下适合单机使用的功能：

- 点歌、待播与播放历史，兼容原有 `songs.tsv` 数据格式。
- 学生发帖与公开浏览；由私密环境配置的指定维护人员可置顶或取消置顶。
- 教师或获权学生发布志愿项目，支持人数上限、顺序候补、自动转正、本人名单管理及 180 天取消限制。
- 自定义奖励、Canadian hours、毕业时长配置、过期项目置底与禁止报名。
- 独立 TSV 持久化和 `--self-test` 隔离自检。

Windows 运行 `run.bat`；macOS / Linux 执行 `chmod +x run.sh && ./run.sh`。仅要求 JDK 17+。名单、教师密码和记录均留在本机，详见 `local-java/README.md`。

它与服务端 Web 版独立，不包含学生密码注册、网页动画、播放器、GPA、媒体上传或多人会话，不用于生产多人部署。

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
