# Mori 使用 DSH Our Free Model

当前接的是 DSH 插件的 OpenAI 兼容模型网关。Mori 继续管理聊天历史、备忘和附件；模型调用经 DSH 转发。安卓 0.1.2 仍连原来的私人 Mori HTTPS 地址，无须换 APK。

## Windows 上使用现有桌面插件

1. 打开 DSH 桌面版，在 Our Free Model 的「网关设置」中开启**本机网关**。保持回环监听，不需要开启局域网中继。启动器会从 DSH 的本机配置读取实际端口与该网关专用密钥，不打印密钥；不要把它贴到聊天或填到 Android。
2. 如果普通 Mori 服务占着 8765，先关闭它的启动窗口，或者为这次启动另设空闲的 `HABITAT_PORT`。双击仓库中的 `Start-Mori-DSH.cmd`，从网关返回的名单选模型。可用 `Start-Mori-DSH.cmd --list-models` 只查模型，不启动 Mori；用 `--model` 指定完整模型 ID。
3. 用现有浏览器页面或 Android 测试「你好」，再请 Mori 发送一个已放入手机附件目录的文件。退出 DSH 后网关也会停止。现有普通 Mori 启动器保持原来的模型配置。

## 行为与边界

- `HABITAT_AI_PROVIDER=dsh-ofm` 只接受回环 `/v1` 地址、明确指定模型 ID，并使用专用 `HABITAT_DSH_OFM_KEY`。参考 `.env.example`。它不会从原有 DeepSeek 配置借密钥。
- 网关地址在本机，推理仍可能走外部模型；Mori 将它视为云端。离线模式停用该路由，附件目录文件名默认不送给模型。用户说出明确文件名时由后端本地匹配；只有主动设置 `HABITAT_MOBILE_SHARE_NAMES=1` 才启用整份候选目录的模型选择。
- 当前这个入口复用 DSH 的模型提供器和网关，不把 DSH 的工具、技能或 agent 会话带进 Mori；后者应在专用 DSH profile 里另接 SDK。
- [插件上游仓库](https://github.com/Ebony-Vinyl/dsh-our-free-model)说明了兼容协议，也区分了 scoped 官方包和第三方裸名包。本次没有替换现有安装。
