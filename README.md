# Eridanus Android (v2.0.0)

基于 Jetpack Compose + Material 3 全面重构的 **Eridanus** 官方 Android 移动控制台及伴侣应用，在视觉风格（黑白极简 Ink/Paper 浅色/深色双主题）及全套核心能力上对齐 **Eridanus WebUI Next**，同时保留安卓原生全局悬浮球、离线屏幕 OCR 及 QQ 长期记忆互通能力。

- 官方文档：<https://eridanus-doc.vercel.app>
- 后端仓库：<https://github.com/AOrbitron/Eridanus>
- WebUI Next 仓库：<https://github.com/AOrbitron/Eridanus-WebUI-Next>

---

## 核心特性

### 1. 统一鉴权及安全策略
- 直接对接 Eridanus WebUI Next 后端（默认 `http://<服务器IP>:5007`），内置纯 Kotlin FIPS-202 **SHA3-256** 密码哈希登录。
- 登录后的单一 Session Token 同时驱动 WebUI Next 全部接口及 `/api/android/*` 伴侣接口，无需重复填写多个密钥。
- 自动检测默认账号密码 `eridanus` 以及后端 `428 DEFAULT_CREDENTIALS_BLOCKED` 策略，强制跳转修改凭据后再解锁 WebQQ 及 CLI 工作台。

### 2. 五大底部主导航 + 完整控制台中心
- **总览（Dashboard）**：动态展示任意协议端实现（Yogurt / NapCat / LLOneBot / Snowluma 等）状态及实时在线计时、人设快切、主/触发模型入口、今日消息收发、功能调用、Token 消耗（API 优先 / 本地估算）、数据库总量、CPU/内存/磁盘进度条、原生 Canvas 24 小时双线趋势图、实时日志 SSE 预览。
- **主人对话（Master Chat）**：原生移动对话界面，支持绑定 QQ 号共享长期记忆、`since_id` 增量同步、`||` 分段打字机效果、图片上传预览、点击全屏双指缩放及无损保存相册。
- **WebQQ**：移动端类 QQ NT 界面，支持群聊/好友筛选、搜索、未读数角标、进群自动滚底、拉取协议端云端历史消息、翻页加载本地缓存、图片发送、Mface 表情发送、引用回复、消息撤回、群成员列表及实时 SSE 消息流。
- **CLI 工作台**：移动端远程调度 Codex / Claude CLI，支持会话列表抽屉、远程目录浏览器、权限模式/模型/思考深度配置、图片附件上传、实时 SSE 流式输出、交互式命令审批及问答回复卡片、Git Diff 弹窗及中途打断/追问。
- **控制台（Console Hub）**：
  - **系统配置**：配置中心（嵌套 YAML 表单编辑 + 数据类型校验 + 注释展示 + 敏感字段遮罩、YAML 源码编辑、跨文件全局搜索、ZIP 备份导入导出）、系统运维（插件热重载、后端重启、GitHub 首选 / GitCode 次选智能更新及实时日志）、应用设置（深浅主题、账号改密、默认绑定 QQ、SSL 选项）。
  - **能力调度**：模型快切（调用上游 `/models` 列表一键切换主模型/触发模型）、人设卡管理（兼容 `.txt` 及 `.png` 角色卡上传/编辑/切换）、功能及 Skill 开关、Mface 表情工坊（批量上传/重命名/批量删除）、功能测试沙箱（模拟群聊/私聊）。
  - **数据监控**：实时日志 SSE 流及历史日志文件查看、数据库可视化管理（分表浏览、可视化增删改行、SQL 查询控制台、VACUUM 压缩）、CoreReply 用户档案管理（印象、记忆槽位、RAG 事实、权限等级）、定时任务计划表（静态/动态任务分组管理及批量清理）、QQ 空间状态管理及快捷发说说。

### 3. 安卓原生悬浮助理
- 全局悬浮球吸附拖动，点击即触发 `MediaProjection` 截屏 + Google ML Kit 离线多语言 OCR（中/英/日/韩）+ Eridanus 多模态分析建议，支持每 4 秒一次的主动感知模式。

---

## 本地编译及测试

### 环境要求
- JDK 17
- Android SDK（`compileSdk 34`，`minSdk 24`，`build-tools 34.0.0`）

### 运行单元测试及打包 APK

```bash
# 运行全部 JVM 单元测试及 MockWebServer 接口测试
./gradlew testDebugUnitTest

# 构建可直接安装的 Debug APK
./gradlew assembleDebug

# 构建 Release APK（支持通过环境变量注入签名 Keystore）
./gradlew assembleRelease
```

Windows PowerShell：

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease
```

构建产物位置：
- Debug APK：`app/build/outputs/apk/debug/app-debug.apk`
- Release APK：`app/build/outputs/apk/release/`

---

## GitHub Actions CI/CD 自动构建及发布

工作流配置文件位于 [.github/workflows/build-and-release.yml](.github/workflows/build-and-release.yml)：

1. **每次 Push / PR 自动验证**：在 Ubuntu Runner（JDK 17）上自动执行 `./gradlew testDebugUnitTest` 单元测试并编译 Debug / Release APK，上传测试报告及 APK 构建产物（保留 30 天）。
2. **推送版本 Tag 自动发布 Release**：
   ```bash
   git tag v2.0.0
   git push origin v2.0.0
   ```
   工作流会自动运行测试、打包 `Eridanus-Android-v2.0.0.apk` 及 `SHA256SUMS-v2.0.0.txt` 校验文件，并自动创建 GitHub Release。
3. **可选 Release 正式签名**：在仓库 Settings -> Secrets 中配置 `ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD` 即可自动产出已签名 Release APK。
4. **手动触发**：在 GitHub Actions 页面点击 **Build, Test & Release Android APK** -> **Run workflow** 即可按需触发构建或发布。

---

## 更新日志

### v2.1.0 (VersionCode: 12)
- **仿移动端 QQ NT 体验重做**：WebQQ 全面升级为类 Android QQ 9.x 界面——顶部 Bot 真实 QQ 头像及在线绿点、圆角胶囊搜索栏、全宽列表及红点未读角标、聊天页自动隐藏底部导航栏并支持系统返回手势、5 分钟消息时间分割线、双侧真实圆形 QQ 头像、非对称气泡及 QQ 蓝己方气泡、引用原消息正文解析、长按引用/复制/`@TA`/撤回、底部内嵌可展开 Mface 表情面板及 `+` 工具盘、快速输入群号/QQ 号直达会话。
- **真实 Bot 账号头像及昵称同步**：连接后端后自动同步协议端真实 QQ 号及昵称，主人对话页顶栏及消息气泡改用真实 Bot QQ 头像（以及主人绑定 QQ 头像），不再固定显示看板娘。
- **修复 WebQQ 浮点时间戳崩溃**：全局引入宽容 `EridanusGson` 解析器，彻底修复 Python `time.time()` 浮点时间戳（如 `1798570773.326877`）触发的 `NumberFormatException`。
- **细节打磨**：清除底部导航栏 Material 3 默认紫色选中胶囊，新增 WebQQ 实时未读红点角标，并同步最新无尖刺 A1 版星翼（Starwing）图标。

### v2.0.1 (VersionCode: 11)
- 更换应用桌面图标（支持 Android 8+ 自适应图标及 Android 13+ 单色主题图标）、登录页徽标、总览顶栏、全局悬浮球及状态栏通知小图标，全面统一为文档站同款星翼（Starwing）小 Logo。

### v2.0.0 (VersionCode: 10)
- 全面迁移至 **Jetpack Compose + Material 3** 单 Activity 架构，采用对齐 WebUI Next 的黑白极简 Ink/Paper 双主题设计。
- 完整接入 WebUI Next 全部控制台模块：总览仪表盘、WebQQ、CLI 工作台、配置中心、模型快切、人设卡、功能/Skill 开关、Mface 工坊、测试沙箱、实时日志、数据库可视化 CRUD、CoreReply 用户管理、定时任务、QQ 空间、系统运维。
- 新增纯 Kotlin FIPS-202 SHA3-256 认证及默认凭据安全强制改密流程。
- 修复悬浮窗 Service 主题包裹及离线中文 OCR 识别器配置。
- 新增完整的 JVM 单元测试及 OkHttp `MockWebServer` 接口联调测试套件，并升级 GitHub Actions 自动测试、打包及发版工作流。

### v1.2.0 (VersionCode: 8)
- 新增类 QQ 聊天全屏大图查看器、双指缩放及一键无损保存至系统相册。

### v1.1.9 (VersionCode: 7)
- 修复 Windows 管道字符编码问题，优化聊天消息及异步图片增量推送。
