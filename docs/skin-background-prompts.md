# HBIC Campus Services · 动态皮肤背景提示词手册

> 版本：v1.3.6 发布稿 · v2 对比度修订 → v3 液态玻璃 → v4 全站玻璃（含 LIGHT / 弹窗 / 登录 / 管理员后台） · 2026-12-24  
> 对应实现：`server/src/main/resources/static/skin.js` + `styles.css` 皮肤段  
> 说明：这些提示词可直接复制给 Kimi，用于重做、复刻或继续迭代同一套网站皮肤。

## 使用说明

- **做整套皮肤**：先贴「主提示词」，再贴对应皮肤的「完整提示词」。
- **只改某一套**：直接复制该皮肤的完整提示词，并在末尾保留「通用硬约束」。
- **只改一个点**：用最后的「二次修改模板」，把「修改 X」写具体，不要重发整份需求。
- 给出的颜色是本项目已验收的基准色；想换色可以替换，但要重新核对亮/暗文字的对比度。

## 一、主提示词（所有皮肤共用）

```text
你是资深网页视觉设计师 + 创意前端工程师。请为 HBIC Campus Services 的现有网站设计「可切换皮肤」的动态背景，并封装为管理员后台可选择的 siteSkin。

现在的站点是原生 HTML + CSS + JavaScript，使用蓝色主按钮、圆角 24px 的卡片、双语文案、响应式布局。学生端包含论坛、点歌台、志愿服务、内嵌 GPA，另有独立 gpa.html。管理员后台 /admin.html 随当前 siteSkin 同步换肤并使用液态玻璃；皮肤配置入口和修改权限仅属于超级管理员 YangDing，其他管理员保持普通后台能力。

请只改皮肤主题和背景渲染，不改信息架构、文案、字号体系、间距和原有功能。做 5 个值：LIGHT（原始浅色，现有 WebGL 极光不动）、DARK（深夜观星）、CHRISTMAS（常青雪夜）、SPRING_FESTIVAL（红金灯火）、SPRING_EQUINOX（柳岸春水）。

硬性约束：
1. 动态背景装在 position:fixed; inset:0; z-index:0; pointer-events:none 的层里；正文、链接、按钮必须在其上，背景不能拦截点击、不能改变任何布局。
2. 用原生 Canvas 2D（或纯 CSS 动画）自包含实现，不用外部图片、字体、CDN 或 API；固定随机种子以便每次构图一致；窗口尺寸变化时等比重建。
3. 绘制按 30fps 节流；devicePixelRatio 最高按 1.5 计；页面不可见时暂停 requestAnimationFrame；切换皮肤要取消旧动画、移除旧层，不叠加多个 canvas。
4. 尊重 prefers-reduced-motion：不启动动画循环，只绘制一张好看的静态构图。
5. 每套皮肤覆盖整套语义变量（--color-text / --color-muted / --color-background / --color-surface / --color-border / --color-accent / --color-on-accent / --color-well / --color-header-bg 等），不能只是换页面背景。不要留下白色硬编码卡片、看不清的灰字或对比不足的按钮；正文对比度至少 4.5:1；三套深色皮肤按下面的「深色模式的可读性与层级底线」执行（正文/表面 ≥10:1、弱文字 ≥7:1、边框/表面 ≥2.3:1）。
6. 桌面 1440px 与手机 390px 都要可读、无横向溢出；不用粗重的粒子雨、刺眼闪屏或会盖住标题的装饰。
7. 后台提供五张可点击预览卡与一个下拉框（点击卡片同步下拉框，下拉框变化也同步选中态），保存到 siteSettings.siteSkin 后公开接口 /api/settings/public 返回该值，主站与独立 GPA 页共用同一套皮肤。
8. 液态玻璃覆盖全部五套皮肤和全站：LIGHT、所有 dialog、登录入口、管理员登录/控制台/设置页等都同款玻璃，详见「全站液态玻璃（v4 修订）」。

交付时列出：文件、变量表、动画参数、reduce 方案、验收截图（1440 / 390；含表单、登录态、独立 GPA 页）。先不要 commit、push、上传或部署，交给我审阅。
```

### 深色模式的可读性与层级底线（v2 修订）

> 来自第一轮审阅反馈：只提亮背景不够；暗色主题如果表面几乎等于背景、边框太淡、文字蹭色，就会“看不清、分不清栏目”。

1. 三层表面必须有明度差：页面底色 --color-background（最深） < 槽 --color-well < 卡片 --color-surface（最亮）。不要把 well 设得比 surface 亮。分段的选中指示器、滑块要放在 surface，外槽 well。
2. 对比度（普通文本，WCAG 2.x sRGB 公式）：正文在 surface 上 ≥10:1；--color-muted / --color-subtle 也需 ≥7:1（不要靠 3–4:1 的弱灰小字来“显高级”）；accent 文字在 surface ≥7:1；--color-on-accent 放在 accent 上 ≥7:1；边框在 surface 上 ≥2.3:1；surface 与 background 的明度比 ≥1.3:1；well 与 surface 至少 1.15:1，让选中态“浮起来”。
3. 大块背景不要用第二种深色蒙版去叠；每张卡用 1px solid var(--color-border)，hover 才用 accent 的 11–12% 作 --color-row-hover。
4. Hero：eyebrow 用 var(--color-accent)（不能继承浅色方案的淡蓝），hero 副标题用 --primitive-muted；深色块里的 quote small / guest chip small / guide label 用 --color-muted。强调色要留出对比余量。
5. 三套夜间皮肤的基准色板（背景 / 表面 / 边框 / 正文 / 弱文字 / 强调）：
   - DARK：#0a1020 / #1b2a43 / #4f6c96 / #f5f8ff / #c2d0e7 / #93c5ff
   - CHRISTMAS：#0c241e / #1a473b / #5a8575 / #fffdf1 / #e2ede4 / #fbd988
   - SPRING_FESTIVAL：#1d0d13 / #42202a / #8b5262 / #fff3de / #e6c8b7 / #f5c96e
   SPRING_EQUINOX 的配色保持原样，不要顺带改动。
6. 改完请给出颜色对比度表，列出：正文/表面、弱文字/表面、强调/表面、边框/表面、表面/背景、槽/表面。看不清就回到 token 层修，不要只改一两个字。


### 液态玻璃材质（v3 阶段记录，作用域已被 v4 扩展）

> 审阅反馈：除 LIGHT 原皮外，主要模块希望像手机桌面毛玻璃小组件：半透明、有模糊和玻璃边沿的高光，近似即可。不要改四套 Canvas 动画。

1. **作用域**：v3 当时只命中 `body[data-skin]:not([data-skin="LIGHT"])`；v4 已扩展到 LIGHT 和 `body.admin-page`（见下一节，以 v4 为准）。四套非浅色都做，SPRING_EQUINOX 保留原来的浅青绿气质与基础 token。
2. **玻璃变量（非 LIGHT 共享）**：`--glass-blur: blur(22px) saturate(155%)`；`--glass-tint: color-mix(in srgb, var(--color-surface) 60%, transparent)`；`--glass-tint-strong: 72%`；`--glass-ink: color-mix(in srgb, var(--primitive-ink) 62%, transparent)`；`--glass-edge: rgba(255,255,255,.38)`；`--glass-edge-strong: .5`；`--glass-sheen: radial-gradient(90% 150% at 0% 0%, rgba(255,255,255,.11), transparent 55%), linear-gradient(135deg, rgba(255,255,255,.06) 0%, transparent 30%, rgba(255,255,255,.02) 70%, rgba(255,255,255,.05) 100%)`；`--glass-shadow: 0 24px 60px rgba(0,0,0,.3), 0 4px 14px rgba(0,0,0,.12), inset 0 1px 0 rgba(255,255,255,.43), inset 0 -1px 0 rgba(255,255,255,.08), inset 0 0 30px rgba(255,255,255,.03)`。
3. **surface 玻璃**（浅色 tint）：`.card, .announcement-bar, .stats-row article, .content-tabs, .song-item` → `-webkit-backdrop-filter` / `backdrop-filter: var(--glass-blur)`；`background: var(--glass-sheen), var(--glass-tint)`；`border: 1px solid var(--glass-edge)`；`box-shadow: var(--glass-shadow)`。
4. **ink 玻璃**（深底浅字的组件不能用 surface tint）：`.welcome-row, .quote-card, .gpa-result-main` 用同一套玻璃，但背景用 `var(--glass-sheen), var(--glass-ink)`。SPRING_EQUINOX 用 `body[data-skin="SPRING_EQUINOX"]:not([data-skin="LIGHT"])` 覆盖 `--glass-ink: color-mix(in srgb, var(--primitive-ink) 92%, transparent)`，并把 sheen 径向改 `.08`、保留白色边 `.7`（白底上不能太亮）。
5. **次按钮** `.secondary-button` 也玻璃：tint-strong 背景、1px glass-edge、内顶高光，hover 边换 --glass-edge-strong；`#forum-refresh` 等保持原来的按钮语义。
6. **FESTIVAL hero**：玻璃 sheen 叠 108deg 渐变 `rgba(59,21,32,.9→.32)`（或原渐变），让右上角烟花仍能透出；其它三套 hero 全用 ink-glass。
7. **坑与验收**：变量覆盖选择器要与共享规则同/更高优先级（`:not([data-skin="LIGHT"])` 提权）；玻璃后复测 1440 与 390：正文≥10:1、弱文字≥7:1 的基线不能因透明白光明显下滑，12px 小字不能闪白；春分 hero 白字对比约 8.9:1；用 `getComputedStyle` 确认非 LIGHT 的 backdrop-filter 为 `blur(22px) saturate(1.55)`。（v4 起 LIGHT 也是玻璃，不能再以 LIGHT 无 backdrop-filter 为验收。）


### 全站液态玻璃（v4 修订）

> 审阅反馈：原皮 LIGHT、所有弹窗、登录入口、管理员后台等全站界面也要延续同款液态玻璃；四套 Canvas 动画与春分原基础色板保持原样。

1. **作用域**：把 v3 的 5 处 `body[data-skin]:not([data-skin="LIGHT"])` 前缀全部替换为 `:is(body[data-skin], body.admin-page)`；补 `:is(body[data-skin="LIGHT"], body.admin-page)` 共享变量：`--glass-ink: color-mix(in srgb, var(--primitive-ink) 86%, transparent)`；`--glass-edge: rgba(255,255,255,.72)`；`--glass-edge-strong: rgba(255,255,255,.9)`；`--glass-shadow: 0 22px 50px rgba(25,45,87,.14), 0 2px 8px rgba(25,45,87,.07), inset 0 1px 0 rgba(255,255,255,.85), inset 0 -1px 0 rgba(255,255,255,.45), inset 0 0 30px rgba(255,255,255,.05)`。其余沿用 `--glass-blur: blur(22px) saturate(155%)`、surface tint 60/72、弱 sheen。
2. **弹窗与登录**：`dialog.rules-dialog, .update-toast, .cookie-banner` 用 surface 玻璃；`dialog.rules-dialog::backdrop` 用 `rgba(10,14,26,.42)` + `blur(16px) saturate(130%)`；`.dialog-close` 用 tint-strong；`dialog.auth-dialog .login-card { border:0; box-shadow:none; background:transparent; backdrop-filter:none }` 防双层玻璃；`.login-intro` 加 30px 圆角的 surface 玻璃；`.header-login-button` 只保留原 `var(--color-accent)` 实底（不要再叠半透明或高光，否则白字对比掉到 4.2），加玻璃描边、内顶高光与 backdrop-filter；`.header-profile` 用 tint-strong 玻璃。
3. **管理员和遗漏模块**：`:is(.admin-title-row, .music-player, .toast:not(.error))` 用 ink 玻璃；`:is(.table-wrap, .skin-settings-card, .slogan-settings-card, .switch-card)` 用 surface 玻璃；再补 `.log-list, .bulk-toolbar, .update-editor-group.technical, .admin-update-section.technical`；`.admin-title-row > .secondary-button` 用半透明白玻璃并换 hover 边；`dialog.image-viewer-dialog` 只加玻璃边与阴影。admin 的输入框、预览缩略图可保持实底以保证可读性。
4. **特异性坑**：替换后共享 `:is(body[data-skin], body.admin-page)` 只有 (0,1,1)，春分的 `body[data-skin="SPRING_EQUINOX"]:not([data-skin="LIGHT"])` (0,2,1) 仍压过它——不要误删 `:not`。LIGHT 的变量覆盖块要放在共享块后，否则会被同/高优先级规则盖掉。
5. **对比度验收**：拿掉 scope 排除后重新跑可见文本审计：LIGHT / DARK / CHRISTMAS / SPRING_FESTIVAL 的 <7:1 项为 0；SPRING_EQUINOX 仍保留原色板里已有的弱对比项（原样不改）。LIGHT hero 白字在 86% ink-glass 上约 8.9:1；登录按钮保持原 accent 对比。动效与 prefers-reduced-motion：LIGHT WebGL 与皮肤 Canvas 都在 reduce 下 500ms 两次 toDataURL 相等。
6. **验收范围**：五套皮肤 1440/390、LIGHT 登录态主站 + 点歌台/GPA、游客登录入口、LIGHT 的 auth/rules dialog、DARK 的 rules dialog、管理员登录页/控制台/设置/皮肤选择器/日志页；所有页面无横向溢出，无控制台异常。仍不 commit/push/deploy。

## 二、DARK ·「静夜观星」

**一句话**：深蓝夜空、安静的大月亮、远山剪影与偶尔划过的流星，像山上的小型天文台。

**基调**：克制的深夜蓝，不要霓虹、赛博紫或高饱和光晕。文字是带一点冷调的月光白。

**色板**：背景 #0a1020；卡片面 #1b2a43；边框 #4f6c96；文字 #f5f8ff；弱文字 #c2d0e7；强调 #93c5ff；强调按钮上的字 #061224。

```text
为 HBIC Campus Services 设计 DARK「深夜观星」皮肤。画面从 #040711 → #081225 → #0d1830 的纵向渐变夜空开始，顶部有两团很淡的星云光晕（≤0.12 透明度），中间留有安静空间给页面内容。
星点 60–230 颗，分布在整屏，少数偏暖金；每颗用不透明度正弦波闪烁，绝大多数是 1px 小点，7% 左右稍大并带四芒星辉。
右上方（约宽 90%、高 12.5% 处）放一轮冷白偏暖的大月亮，半径 clamp(36px, 5vw, 78px)，外圈有柔和光晕，内部画 2–3 个淡淡的陨石坑即可，不要画成卡通红脸或表情。
底部 10%–20% 叠两层深蓝山脊剪影，用贝塞尔曲线勾出很缓的山线；山体尽量暗，不能干扰正文。
流星每 4.5–10 秒随机一颗，从右上向左下划，持续 0.8–1.3 秒：细长线性渐变拖尾，尾端淡出，不爆炸，不刷屏。
配色：背景 #0a1020、表面 #1b2a43、边框 #4f6c96、正文 #f5f8ff、弱文字 #c2d0e7、强调 #93c5ff、强调按钮文字 #061224。所有按钮/卡片/表单要一起换，不能出现刺眼的白色块。
动效只做星点闪烁、月亮光晕呼吸、流星和很轻的星云位移；30fps，prefers-reduced-motion 时只画静止星图。不要出现霓虹紫、赛博朋克、太空飞船、密集粒子或炫光遮字。
```

## 三、CHRISTMAS ·「常青雪夜」

**一句话**：深松绿冬夜、缓慢的绿色极光、三层飘雪和带雪的松树剪影，暖金色只做点睛。

**基调**：沉静的常青松林与雪夜，暖金色灯光，像在木屋里看雪；拒绝大红大绿和商场促销感。

**色板**：背景 #0c241e；卡片面 #1a473b；边框 #5a8575；文字 #fffdf1；弱文字 #e2ede4；强调 #fbd988；强调按钮上的字 #211a05。

```text
为 HBIC Campus Services 设计 CHRISTMAS「常青雪夜」皮肤。天空从 #051513 到 #08201e 再到 #0b2b27 的深松绿渐变。
顶部 18%–22% 的区域有 2 条半透明的极光光带，用绿色/青蓝的线性渐变，上下轻微波动（自然的不规则正弦波，不要彩虹色带），透明度不超过 0.18。
背景有 12–18 团暖金色 bokeh 光斑，大小不一，非常淡；还有慢慢飘落的三层雪：近层大而少、中层适中、远层细而多，总共 70–190 个，每片有水平摆动，循环下落；偶尔放 6 辐晶体雪片（线条细、白色、低透明）。
底部两角各几棵带雪帽的松树剪影：深绿松针分层三角形，用 2–3 个明度的绿色，雪帽是半透明的浅色。桌面 6 棵，左右错落，中间留空给内容；手机只留 2 棵且不挡卡片。
金色点题：标题上方的小字/强调色用 #fbd988，按钮用金底深字。不要圣诞老人、麋鹿表情、红白拐杖糖、霓虹灯文字或整屏红绿。
配色：背景 #0c241e、表面 #1a473b、边框 #5a8575、正文 #fffdf1、弱文字 #e2ede4、强调 #fbd988、强调按钮文字 #211a05。
动效：极光横向慢移、雪花飘落、松树不动；30fps。prefers-reduced-motion 时只显示一张完整的雪夜静帧。正文区不能被雪花盖住，表单和输入框也要清晰可读。
```

## 四、SPRING_FESTIVAL ·「灯火守岁」

**一句话**：酒红夜色里两盏「福」字灯笼轻摇，金尘漂浮、孔明灯升空，远处左右两侧的烟花一簇簇绽开。

**基调**：有年味但不俗气；酒红是夜，金色是灯火，烟花用金、橙、玫红、米白和一点玉色。

**色板**：背景 #1d0d13；卡片面 #42202a；边框 #8b5262；文字 #fff3de；弱文字 #e6c8b7；强调 #f5c96e；强调按钮文字 #2c110b。

```text
为 HBIC Campus Services 设计 SPRING_FESTIVAL「灯火守岁」皮肤。底色是酒红夜空：#17050a → #2a080f → #3d0e16；顶部有很淡的暖红光晕。下方有几条横向金色细线波浪，透明度 ≤0.1。
左右上方各挂一盏红灯笼（桌面约在 x=5% 与 95%，离顶部 10%–18%；手机收窄到 8.5%/91.5%）：椭圆红灯笼 + 金色灯帽和流苏 + 明显的暖色光晕，中心用毛笔感字体写「福」。整盏灯笼以顶部挂点为轴，慢慢摆动 ±3°–4°。
背景漂浮 35–70 颗金尘：小方块，大小 1–2.8px，缓慢上下浮动并闪烁。再放 6 盏小孔明灯从底部向上飘，透明度低，不要抢眼。
烟花（重点）：约每 1.5–3.1 秒发射一发，同时最多 2 个；从画面左右两侧上升，到画面上部（高度 12%–42%）炸开。每簇 80–110 个火花，形状要有经典「环形 + 放射状」两层，颜色从金 [255,207,118]、橙 [255,154,108]、玫 [255,109,135]、米白 [255,232,168]、玉 [129,229,193] 里选，偶尔混一点白色闪点。火花寿命 1.25–2.55 秒，速度要够大（非环形 58–248、环形 118–150），阻尼让它们先快后慢，线条用 lighter 叠加；另有一团很短的风扇状中心光晕。
为了让烟花能在 hero 后面看见，在桌面端（≥761px）把 .welcome-row 的背景从左侧纯 #3b1520 过渡到右侧半透明：0–52% 实色，63% rgba(59,21,32,.9)，82% rgba(59,21,32,.55)，100% rgba(59,21,32,.32)。文字所在的左半边保持实底，不能影响可读性；手机上保持实底。
配色：背景 #1d0d13、表面 #42202a、边框 #8b5262、正文 #fff3de、弱文字 #e6c8b7、强调 #f5c96e、强调按钮文字 #2c110b。
动效克制、有节奏：灯笼摇摆、金尘浮动、孔明灯上升、烟花明灭淡出；30fps，不闪白，不要烟花盖住正文。prefers-reduced-motion 时画约 2.3 秒处的静态帧（包含一簇烟花和两盏灯笼），不启动动画。
```

## 五、SPRING_EQUINOX ·「柳岸春水」

**一句话**：浅青春绿的水墨春日，柳枝从两侧垂下随风摆动，小桥横跨流水，花瓣落下，燕子轻快掠过。

**基调**：湿润、清透、诗意。近似中国水彩/淡墨的青绿山水，不是荧光绿。

**色板**：背景 #eef6ee；卡片面 #fbfef8；边框 #c5dcd0；文字 #163c33；弱文字 #4c6d61；强调 #1f7a63；强调按钮文字 #ffffff。

```text
为 HBIC Campus Services 设计 SPRING_EQUINOX「柳岸春水」浅色春日皮肤。天空从 #f1f8f0 → #e4f2e8 → #d8ebe2 的薄荷青绿渐变，左上有一块很暖的日光光晕（低透明）。
中景是几层青绿色远山，用低饱和的渐变水墨块面，层层叠加透明度渐淡。下方是湖面/春水：22 条很细的浅白涟漪线横向摆动，另有约 14 个柔和的水光斑；不要做成海浪。
画面中下位置有一座石拱桥（用 quadraticCurveTo 画桥洞，桥面和栏杆是米灰/青灰色，宽度 min(760px, 92vw)），桥身倒影融到水里；桌面能看到完整桥，手机不收在中间被裁掉，缩小到可辨认。
两侧垂下柳枝：左 8 条、右 4 条（手机左 4 右 2），每条从顶部边缘下垂 20%–59% 视口高，有轻微的弯度和风摆（振幅 12–26，越靠梢摆得越明显）。枝条上点缀细长叶片（每枝 10–20 片），用 3 种浅深不同的柳绿，叶子随枝偏摆。
飘落的花瓣 18–44 片，米白到淡粉，慢速下落并旋转，横向有轻微漂移；再放 3 只小燕子，用两段 quadraticCurve 画简单剪影，轻轻扇翅膀、缓慢飞过。
配色：背景 #eef6ee、表面 #fbfef8、边框 #c5dcd0、正文 #163c33、弱文字 #4c6d61、强调 #1f7a63。不要高饱和翠绿、不要荧光粉樱花雨；柳叶和小桥不能压住主标题和表单。
动效：柳枝摇曳、水面涟漪、花瓣飘、燕子飞；30fps。prefers-reduced-motion 时只画一张安静的春日静帧。
```

## 六、二次修改模板（给 Kimi）

```text
请只修改【皮肤名 / 文件位置】中的【具体对象】，保持其他皮肤、HTML 结构、文案和布局不变。
现状：【贴当前现象 + 期望效果，最好附 1440px 或 390px 截图】。
验收：1440 与 390 宽度可读；不出现横向滚动；prefers-reduced-motion 下仍为稳定静帧；不新增外部请求；改完请跑测试并列出修改的文件。
```

## 七、可选：概念图 / 静帧美术提示词（英文）

> 只在需要先做氛围图、海报或给设计师参考时用；本项目实际背景是代码绘制的动态 Canvas，不依赖任何图片文件。

- DARK：`Quiet midnight observatory website background, deep navy sky, soft nebula haze, sparse twinkling stars, large pale moon upper right, layered mountain silhouettes, one delicate shooting star, restrained luxury editorial, negative space, no text, 16:9`
- CHRISTMAS：`Evergreen winter night website background, deep pine green, soft flowing aurora ribbon, gentle layered snow, frosted pine silhouettes in the lower corners, warm golden bokeh, cinematic calm, clean negative space, no text, 16:9`
- SPRING_FESTIVAL：`Lunar New Year night website background, burgundy red, two glowing red lanterns with gold tassels, floating golden dust, sky lanterns, gold orange rose jade fireworks in upper corners, warm and premium, negative space for hero copy, no text, 16:9`
- SPRING_EQUINOX：`Poetic spring equinox website background, pale jade ink wash landscape, weeping willow branches framing the sides, stone arch bridge over rippling water, drifting petals, three swallows, soft daylight, airy negative space, no text, 16:9`

## 八、验收清单（发给 Kimi 的最后一句话）

```text
请按以下清单逐项自检并截图：① 五套皮肤从后台切换并保存后，公开 siteSkin 与主站/独立 GPA 页一致；② LIGHT 保持原 WebGL 极光与主题色，但也套上液态玻璃；③ 1440 与 390 宽度无横向溢出，导航、表单、按钮可读可点；④ 每套都有独立动画循环且切换后不残留旧 canvas；⑤ prefers-reduced-motion 时画面稳定；⑥ 控制台零报错；⑦ 不 commit、不 push、不上传、不部署，等我审阅。
```

---

配套审阅文件：`verification/skins-preview/`（开发截图）、`deliverables/skins-review-v4/`（审阅包，v4 全站液态玻璃）。