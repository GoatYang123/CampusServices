# 测试、发布与排障

## 目录

1. 项目事实
2. 本地构建与测试
3. 功能验证矩阵
4. Workbench 发布
5. 常见故障
6. 交付检查

## 1. 项目事实

- 后端：Java 17、Spring Boot、Spring MVC、Spring JDBC、Jakarta Validation。
- 数据：H2 文件数据库和 TXT 学生名单，私密值由环境变量注入。
- 前端：`server/src/main/resources/static/` 下的原生 HTML、CSS、JavaScript，无框架运行时。
- 测试：`server/src/test/`，使用 Maven Wrapper。
- 音乐：本机 NeteaseCloudMusicApi 默认监听 `127.0.0.1:7300`，主服务通过 `NETEASE_API_ROOT` 连接。
- 生产：systemd 运行 `campus-melody` 与 `campus-netease`，反向代理到主服务；以服务器当前 unit 和 README 为准。
- 单机 `local-java/` 仅用于课堂演示，不用于多人生产部署；保留旧点歌 TSV 格式，另支持志愿报名与候补、三人置顶和本地 TSV 持久化，使用 `java -cp out CampusMelodyCli --self-test` 做隔离自检。

## 2. 本地构建与测试

Windows：

```bat
cd server
mvnw.cmd clean test
mvnw.cmd clean package
```

macOS / Linux：

```bash
cd server
./mvnw clean test
./mvnw clean package
```

前端语法检查：

```bash
node --check src/main/resources/static/app.js
```

需要 Kimi Work 预览时使用：

```bash
cd server
npm run dev -- --host 0.0.0.0 --port 7100
```

该命令仍启动 Java 服务。迭代验证后停止进程，不把临时开发服务器留给用户。

### 隔离要求

- 使用独立 H2 数据库、测试名单、测试管理员和空媒体目录。
- 测试网易云使用本机 API，关闭通用 unblock，不把真实账号 Cookie 写入测试源码。
- 重复回归前重建隔离数据库，避免“每名学生只能点歌一次”等既有数据造成假失败。
- 不把 409 等业务约束一律当成代码故障；先核对测试数据状态。

## 3. 功能验证矩阵

### 公开与认证

- 游客读取论坛、待播、历史和公开更新日志成功。
- 游客搜索、点歌、播放、歌词、网易云账号和二维码创建返回 401。
- 学生登录、退出、持久登录恢复和 CSRF 写操作符合预期。
- 管理后台仍需独立管理员认证，学生导航无入口。

### 音乐

- 搜索返回权威标题、歌手、封面、时长，提交点歌时服务端重新读取详情。
- 免费歌曲返回官方 CDN 地址并实际取得音频字节，不只是 JSON 中有 URL。
- VIP 匿名场景明确显示官方试听；连接账号后才按该账号权限判断完整播放。
- 播放地址过期刷新、一次临时失败重试、暂停继续和进度拖动有效。
- 歌词时间有序，当前行随音频更新，点击可跳转；无歌词不阻塞播放。
- 二维码创建和 801／802／803／800 状态处理正确；803 后凭证只写服务端会话。
- 切换论坛、点歌台和 GPA 后播放器仍固定底部且继续播放。

### 志愿服务与教师

- 后台可单人添加教师、单个删除、全选批量删除和 TXT 导入；教师用独立密码登录并默认取得审核、视频和志愿权限。复选框为 18px，姓名在左侧单行显示，删除按钮靠右，手机端不横向溢出。
- 隔离项目中由两名学生依次报名：第一人取得正式名额，满员后的第二人进入有序候补；重复报名返回 409。
- 教师只能查看和移除本人项目的参与者；移除第一人后最早候补自动转正，其他教师和其他学生不能越权删除项目。
- 学生首次取消正式参与成功，180 天内第二次取消返回 409；候补随时可取消，过期项目灰色置底且不能报名。
- 自定义奖励显示实际输入文字，人数重置为 1，奖励种类数随项目变化；桌面与 375px 视口无横向溢出，切换动画结束后不残留位移。
- 分别核验教师、获权学生、普通学生和游客：前两者显示发布区，教师提示仅教师可见；普通学生与游客显示全宽报名指南，只有游客显示登录按钮。

### 论坛置顶

- 普通学生调用置顶接口返回 403，未登录返回 401，写操作继续校验 CSRF。
- 分别使用 Yang Goat、YangDing、Jaychen 验证置顶或取消置顶任意公开帖子，不需要额外授予审核员权限。
- 多个置顶帖子按置顶时间倒序排列，普通帖子仍在置顶内容之后；公开页面显示置顶标识，非授权用户不显示操作按钮。

### 媒体与界面

- 图片 2M、头像 1M 限制和服务端压缩有效，帖子图默认预览且可放大。
- 未授权视频按钮显示权限提示；授权上传显示进度，超过 100M 拒绝，不触发转码。
- 桌面和 375px 手机视口无横向溢出，底部控件至少 44px，弹窗可关闭并支持键盘。
- 手机端三横线按钮可展开和收起完整导航，栏目选择后自动收起，点击外部和 Esc 可关闭；桌面端不显示三横线且原导航保持可见。
- 登录身份、点歌内容和后台功能的白色指示器均可准确滑动到当前标签，快速切换不跳动；375px 下位置一致，减少动态效果时不产生动画对象并直接到位。顶部导航选中蓝色保持低对比，桌面端滑动块准确跟随当前栏目且无横向溢出，手机折叠菜单不显示横向指示器。
- 冷启动检查 HTML、JS、CSS 和 API 请求，无新增 404 或未处理脚本错误。
- 后台逐一套用五套皮肤，检查缩略卡/下拉框联动与保存生效、主题配色、Canvas 动态背景、主站及独立 GPA、表单可读性；验证 1440px 与 375–390px 无横向溢出、prefers-reduced-motion 静态回退、LIGHT 可恢复原始背景。三套夜色皮肤还需核对对比度：正文/表面 ≥10:1、弱文字/表面 ≥7:1、强调/表面 ≥7:1、边框/表面 ≥2.3:1、surface/background ≥1.3:1、well 比 surface 暗（选中态 lift），并确认 SPRING_EQUINOX 的原 token 色板与动画代码未变。v3 再检查所有非 LIGHT 皮肤（含春分）：卡片/hero/quote/content-tabs/stats/song 条/次按钮有 backdrop-filter 与玻璃描边高光，（v3 时 LIGHT 未命中玻璃，v4 已扩展到 LIGHT/admin，见下）；春分 hero/quote 用 --glass-ink 92% 保住白字，采点确认有足够对比，浅色表面玻璃仍可读；1440 与 390 无横向溢出，滚动后内容与边缘高光不遮字。
- 后台分别使用普通管理员和 YangDing：普通管理员看不到皮肤配置入口，修改皮肤接口返回 403 且当前主题不变，其他设置仍可保存；YangDing 的会话返回 superAdmin=true，可选择并保存五套皮肤。后台登录页和控制台均应用当前皮肤，暗色后台不被 admin-page 强制回退为浅色玻璃参数。
- 分别验证普通学生、获权学生、教师与游客的点歌审核权限：普通学生和游客接口返回 401/403 且看不到入口，获权学生与教师可审核、修改播放状态、删除及批量操作；后台单独与批量授权、收回均生效，撤销后接口立即拒绝，后台不再显示歌曲管理页。
- 后台分别修改论坛、点歌台、志愿服务和 GPA 的主副标题，保存后公开接口返回新值，页面欢迎区同步显示，主站内嵌 GPA 与独立 gpa.html 均须核验独立 GPA 标题和说明；未提供新字段的旧请求保留已有配置，版本日志不变。
- GPA 考核项目拖动手柄可改变顺序，支持触屏 pointer events 和键盘上下键；放置后显示未保存，保存课程并重开后按 item_order 还原，375px 下布局不溢出。

## 4. Workbench 发布

1. 确认当前版本与更新日志，运行完整测试并生成 `target/campus-melody.jar`。
2. 备份当前 JAR、`students.txt`、`data/` 和私密环境文件；不得用仓库文件覆盖生产数据。
3. 优先在侧边栏浏览器的 Workbench 文件管理器上传到 `/home/admin`，等待上传与服务器写入全部完成。
4. 用 `stat -c '%s'` 和 `sha256sum` 比对本地产物与远端文件。浏览器显示“上传成功”但服务器无文件时，不上线。
5. 先安装到同目录临时文件，再原子移动：

```bash
sudo install -o root -g root -m 0644 /home/admin/campus-melody.jar /opt/campus-melody/campus-melody.jar.new
sudo mv /opt/campus-melody/campus-melody.jar.new /opt/campus-melody/campus-melody.jar
sudo systemctl restart campus-melody
```

6. 检查：

```bash
systemctl is-active campus-melody
systemctl is-active campus-netease
curl -fsS http://127.0.0.1:7100/api/settings/public
curl -fsS http://127.0.0.1:7100/api/updates/latest
curl -fsS https://hbicdg.xin/api/updates/latest
```

7. 再查公开静态资源、游客 401、最新用户日志和后台技术日志。正式站不做测试账号或内容写入。
8. 删除上传临时 JAR 和测试响应，保留旧版回滚包。停止本地测试进程并记录剩余磁盘空间。
9. 未经用户明确要求，不提交或推送 Git 变更；发布标签只在完整测试后按用户指定版本创建。每次上传 Git 前必须更新 README，上传后继续执行本部署流程并确认正式站健康，不能只交付提交记录。

## 5. 常见故障

### 海外服务器搜索正常但播放地址为空

- 检查 NeteaseCloudMusicApi 的 `anonymous_token`、xeapi 初始化和上游响应，不只看 systemd `active`。
- 当前部署可使用项目自带 `ENABLE_RANDOM_CN_IP=true` 处理官方接口连通性；保持 `ENABLE_GENERAL_UNBLOCK=false`。这不等于会员权限，也不能把空地址改写成第三方音源。
- 分别验证免费歌曲和 VIP 官方试听，确认返回字段与真实音频响应。

### 替换后短暂 502

- 先用内网健康接口等待 Spring Boot 完成初始化，再查公网。
- 持续失败时读取 `systemctl status` 和 `journalctl`，确认端口、数据库和配置，不盲目连续重启。

### 前端看似旧版

- 核对 HTML 中 JS/CSS 的版本和缓存参数，再确认浏览器实际下载内容包含新功能。
- 检查播放器是否挂在 `main` 内或切换服务时调用了停止函数；全局播放器应位于 `body` 级固定容器。

### 网易云授权异常

- 检查 803 响应中的白名单 Cookie 和会话保存，不输出凭证。
- 账号 Cookie 用 JSON POST 发给本机 API，避免 URL 与访问日志泄露。
- 二维码失败允许刷新和有限轮询重试；关闭弹窗、换码或退出登录时使旧轮询失效。

## 6. 交付检查

- 说明版本是否变化及原因。
- 列出用户可感知变化和后台技术变化。
- 列出 Maven、接口、真实浏览器、手机视口和正式站检查的实际结果。
- 单独说明未真实扫码、未验证会员账号或其他未覆盖场景。
- 给出一个最相关的下一步，不附无依据的“全部正常”结论。 v4 还要检查：LIGHT 学生端、auth/rules dialog、游客登录入口、管理员登录页/控制台/设置/皮肤选择器/日志页都有 backdrop-filter 玻璃（LIGHT/admin 用白边+86% ink 变量），admin 的 .table-wrap/.skin-settings-card/.switch-card/.log-list/.bulk-toolbar 等也玻璃；所有颜色与对比审计仍通过，1440/390 无横向溢出，LIGHT 的 WebGL 与皮肤 Canvas 在 reduced-motion 下稳定静帧。
