# Mori 安卓更新原型

首个原生壳只验证本地备忘、角色点按与 APK 覆盖升级。当前版本不含模型聊天、DSH 构建任务、远端下载或悬浮窗。「选择新版 APK」使用安卓文件选择器；应用校验包名、当前签名和递增版本号，再交给系统安装器确认。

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

后续顺序：先在真机验收这两个包，再接仅本地的 DSH 开发任务与工件构建，最后把通过构建的 APK 接到私人更新卡。Android 应用更新条件见 [Android 官方文档](https://developer.android.com/google/play/app-updates)。
