# HBIC 校园服务 · 单机 Java 版

这是 `local-java/` 的无依赖命令行演示版，适合课堂或单台电脑使用，不替代多人 Web 版。

## 运行

仅要求 JDK 17+：

- Windows：运行 `run.bat`。
- macOS / Linux：先执行 `chmod +x run.sh`，再运行 `./run.sh`。

首次使用前，在程序目录创建 UTF-8 的 `students.txt`，每行一名学生。教师及获权学生名单分别使用 `teachers.txt` 和 `volunteer-students.txt`，可以不提供。

教师密码不写入仓库，通过环境变量 `CAMPUS_TEACHER_PASSWORD` 或启动参数 `--teacher-password=` 提供。未配置时不能登录教师账号。置顶与志愿维护身份分别通过 `CAMPUS_FORUM_PIN_OPERATORS` 和 `CAMPUS_VOLUNTEER_MAINTAINERS` 以逗号分隔配置，真实姓名仅保存在私有部署配置中。

## 已同步功能

- 点歌：学生登录、每人一次、待播与历史、教师管理播放状态。
- 论坛：学生发帖、公开浏览；仅由环境变量配置的指定维护人员可置顶或取消置顶，置顶帖子优先显示。
- 志愿服务：教师或获权学生发布项目，人数上限、顺序候补、空位自动转正。
- 学生每 180 天最多取消一次正式参与，候补可随时取消。
- 教师只能管理本人项目的报名名单；发布者只能删除本人项目，指定维护人员可执行开发者维护。
- 自定义奖励、Canadian hours、毕业所需时长、过期项目置底并禁止报名。
- 游客可浏览公开内容。

## 启动参数

| 参数 | 默认值 | 用途 |
| --- | --- | --- |
| `--students=` | `students.txt` | 学生名单 |
| `--teachers=` | `teachers.txt` | 教师名单，可选 |
| `--volunteer-students=` | `volunteer-students.txt` | 可发布项目的学生名单，可选 |
| `--data=` | `data/songs.tsv` | 点歌记录，兼容旧格式 |
| `--volunteer-data=` | `data/volunteer.tsv` | 志愿项目、报名、候补及取消记录 |
| `--forum-data=` | `data/forum.tsv` | 论坛与置顶记录 |
| `--teacher-password=` | 环境变量 | 教师密码，不推荐写入共享脚本 |
| `--graduation-hours=` | `40` | 毕业所需 Canadian hours |

名单和数据文件均只保存在本机，不应提交到仓库。

## 自检

```sh
java -cp out CampusMelodyCli --self-test
```

自检会在系统临时目录创建隔离数据，验证重复报名拦截、候补转正、180 天取消限制、项目删除权限、配置化维护人员置顶及数据重新加载，不读取正式名单或记录。

## 与 Web 版的边界

单机版不包含网页布局、切换动画、网易云播放、GPA、图片或视频上传、AI 审核和多人会话。Web 专属功能以 `server/` 为准。
