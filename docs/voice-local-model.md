# Mori 语音与本机推理

## 手机上的语音聊天

安装语音版 APK，连接原来使用的私人 HTTPS 地址，然后点聊天区「🎙 说话」。识别期间能看到临时文字，系统判定说完后发送最终文字。说完也可点「说完了」结束录音。Mori 后端用当前配置的模型（也可以是 DSH SDK）生成回复，手机收到文字后朗读；点「停止朗读」可打断播放，离开页面会停录音和朗读。

默认尝试 Android 12+ 的本机语音识别和已装好的中文离线语音。没有本机资源时仍可打字，也可主动勾选「允许系统语音服务联网」，改用手机系统提供的语音服务。Mori 服务只收到识别后的文字，不上传录音。本版是轮流说话：有即时转写，模型回复完成后朗读；没有流式语音合成和双工通话。

## DSH + 本机模型

双击 `Start-Mori-Local.cmd`。它会在回环端口 5107 启动已有的 KoboldCpp，读取本机模型 ID，再用 `dsh-sdk-local` 启动 Mori。结束启动窗口时一起关闭本轮创建的推理进程；不会停掉另一个已经运行的服务。如果 8765 已被普通 Mori 占用，先关闭旧窗口。安卓仍连同一个私人 HTTPS 服务，端口 5107 和模型文件不暴露给手机。

首次需要完整 GGUF。默认位置是 `work/local-models/qwen2.5-0.5b-instruct-q4_k_m.gguf`；也可用 `--model-file` 指向自己已有的 GGUF。这里的 [Qwen2.5-0.5B-Instruct](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF) 是轻量可用基线，不应把它的中文表达和工具规划能力等同于大型模型。CPU 默认启用；知道本机驱动兼容时可用 `--vulkan`。如果只想让 Mori 直连本机推理，可加 `--direct`。

此模式只接受显式配置的回环 `/v1` 推理地址，不接 18899 的 Our Free Model 网关，也不读取 OFM 或 DeepSeek 云密钥。默认开启 Mori 的离线模式；真实本机推理仍可运行。安卓与宿主之间仍需有网络路径；断外网和手机关掉所有网络是两回事。离线识别和朗读是否可用取决于手机的语音组件。

语音实现参考 [Android SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer)。
