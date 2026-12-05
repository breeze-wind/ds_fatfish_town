# Mori 安卓更新原型

当前原型包含手机聊天、附件预览下载、本地备忘及 APK 更新入口。DSH 自动构建和悬浮窗尚未连接。「选择新版 APK」使用安卓文件选择器；应用校验包名、当前签名和递增版本号，再交给系统安装器确认。

## 安卓附件卡

大肥鱼回复的附件会直接显示在消息下面，来自本机运营者配置的附件目录。「附件试用」仍可独立粘贴 HTTPS 文件直链。下载不跟随重定向，也不解析登录或分享网页。手机历史消息通过「连接／刷新聊天」刷新，旧卡下载链接过期时可刷新后再点。

- **预览**：音视频由 Android 播放器在线播放；图片、短 UTF-8 文本和 PDF 首页从链接即时加载预览。播放依赖手机支持的格式；Office、ZIP 和未知文件通过其他应用打开。
- **下载**：保存到 Mori 私有存储。完成后原卡会显示「打开」「分享」，不必自己找下载目录。单文件下载上限 128 MB。PNG/PDF 等即时预览最大 24 MB，纯文本最大 256 KiB。
- **APK**：下载后原卡显示「安装更新」，走现有包名、签名、递增版本校验。其他附件通过系统选择器打开。
- 已下载文件存于手机的 Mori 私有目录。试用卡可用「移除附件」清理。聊天附件的原始记录由服务保存。

## 开启私人手机聊天

1. 在 Mori 服务所在主机的项目目录创建 `data/mobile-outbox`，放入明确允许大肥鱼发送的文件。仅直接放入的普通文件可出现在候选目录，不扫描整个电脑。给文件取容易识别的名字；目前最多 32 个候选、单个最大 128 MB。
2. 启动服务前设置环境变量 `HABITAT_MOBILE_RESIDENT`（已有角色 ID）、`HABITAT_MOBILE_TOKEN`（用 `python -c "import secrets; print(secrets.token_urlsafe(32))"` 生成唯一值）。默认目录可用 `HABITAT_MOBILE_OUTBOX` 覆盖。把服务保持在回环地址；使用你控制的私有 HTTPS 反向代理，只转发 `/mobile/chat` 和 `/mobile/files/`。聊天使用令牌鉴权，附件链接签名有效期 30 分钟。不要把内网连接令牌发到群聊。
3. 打开 APK，填写上述 HTTPS 根地址和令牌，点「连接／刷新聊天」。发送「把 demo.pdf 发给我」即可试用命名文件。已有聊天和备忘仍在原角色上。该入口不会公开原浏览器页面、世界管理或模型密钥操作。
4. 本机模型可以按文件名和语义挑附件；云端默认不读取整个文件名列表，用户明确点名时由服务匹配。需要云模型按描述挑选时，由运营者设置 `HABITAT_MOBILE_SHARE_NAMES=1`，这会把候选文件名发给模型。不会把文件内容发给模型。

手机接口协议：`GET /mobile/chat` 和 `POST /mobile/chat` 需要 Bearer 令牌；发送体为 `{"message":"…"}`。响应中每条助手消息的 `attachments` 含 ID、名称、类型、大小和短期签名路径。附件路径支持 `GET`、`HEAD` 与单段 `Range`，可原位播放及拖进度。环境变量须设置在服务进程；修改 `.env.example` 不会自动开启。

## 聊天语音

连接 Mori 后点「🎙 说话」。默认尝试本机语音识别；如果手机没有支持的中文离线组件，可继续打字，或自行勾选系统语音联网。语音转换成文字后走原有聊天，最终回复由手机朗读。细节见 [语音与本机推理](../docs/voice-local-model.md)。语音版的构建参数为 `-PmoriVersionCode=4 -PmoriVersionName=0.1.3`。

## 构建两个私测包

准备 JDK 17、Gradle 8.11.1、Android SDK Platform 35 和 Build Tools 35.0.0。使用同一 Windows 用户和 Gradle 配置构建两包，以复用同一调试签名。将 SDK 路径设置到 `ANDROID_HOME`，或写进忽略的 `android/local.properties`。从仓库根目录运行：

~~~powershell
powershell -NoProfile -File scripts/build_mori_android_preview.ps1 -Gradle '你的 Gradle 路径\bin\gradle.bat'
~~~

输出在 `work/android-preview/`，不提交 APK 或签名。调试签名只给这一对本机构建的试用包；长期分发前选定单独发行签名，避免换签名后无法保留已有手机数据。DSH 的开发工作区不应有发行签名私钥。

## 真机验收

1. 装 `Mori-0.1.0.apk`，打开后保存一条备忘。让 v2 文件能在手机文件选择器里打开。
2. 在 v1 点「选择新版 APK」，选 `Mori-0.1.1.apk`。若系统要求允许此来源安装，授权后返回并点「继续安装已选版本」，随后按系统提示安装。
3. 打开新版，确认旧备忘仍在，并实测新增的「10 秒专注体验」到点振动。这是前台原生功能，退出页面后计时器不会继续。
4. 再选 v1 安装包，应在打开系统安装器前提示版本号较低。

构建工具也可使用 `:app:assembleDebug -PmoriVersionCode=3 -PmoriVersionName=0.1.2 -PmoriFocusTimer=true` 生成当前聊天附件版。后续还需真机验证，以及把 DSH 构建工件接入现有附件目录；APK 更新仍由用户点击文件卡启动。Android 应用更新条件见 [Android 官方文档](https://developer.android.com/google/play/app-updates)。
