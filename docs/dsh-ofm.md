# Mori 使用 DSH Our Free Model

当前接的是 DSH 插件的 OpenAI 兼容模型网关。Mori 继续管理聊天历史、备忘和附件；模型调用经 DSH 转发。安卓 0.1.2 仍连原来的私人 Mori HTTPS 地址，无须换 APK。

## Windows 上使用现有桌面插件

1. 打开 DSH 桌面版，在 Our Free Model 的「网关设置」中开启**本机网关**。保持回环监听，不需要开启局域网中继。启动器会从 DSH 的本机配置读取实际端口与该网关专用密钥，不打印密钥；不要把它贴到聊天或填到 Android。
2. 如果普通 Mori 服务占着 8765，先关闭它的启动窗口，或者为这次启动另设空闲的 `HABITAT_PORT`。双击仓库中的 `Start-Mori-DSH.cmd`，从网关返回的名单选模型。可用 `Start-Mori-DSH.cmd --list-models` 只查模型，不启动 Mori；用 `--model` 指定完整模型 ID。
3. 用现有浏览器页面或 Android 测试「你好」，再请 Mori 发送一个已放入手机附件目录的文件。退出 DSH 后网关也会停止。现有普通 Mori 启动器保持原来的模型配置。

可以先运行以下命令验收模型。选择 `--list-models` 实际返回的免费模型 ID。探测只发送一条固定测试消息，不读聊天数据库或业务附件。

~~~powershell
python -X utf8 scripts/run_mori_ofm.py --list-models
python -X utf8 scripts/run_mori_ofm.py --model our-free-model/kilo-auto/free --probe
~~~

带 `--probe` 验证网关实际生成回复。可加 `--sdk` 来测 DSH SDK 路线。

## Linux ECS 独立 OFM

在 ECS 可以运行 [OFM 独立服务](https://github.com/Ebony-Vinyl/dsh-our-free-model/blob/v3.1.2/packages/standalone/README.md)，Mori 从同一台服务器的回环地址请求模型。OFM 使用自己的设置文件与网关密钥，Android 继续连接 Mori 的 HTTPS。部署时用 `--no-lan` 关闭中继。

在服务器上使用独立版的实际数据目录。模型名称和桌面插件可能不同，以网关清单为准。3.1.2 独立网关返回的是 `kilo-auto/free`：

~~~bash
python scripts/run_mori_ofm.py --standalone --settings /path/to/ofm/settings.json --list-models
python scripts/run_mori_ofm.py --standalone --settings /path/to/ofm/settings.json --model kilo-auto/free --probe
~~~

容器里运行 Mori 时，保证它能访问同一回环网关，例如共享宿主网络并让 Mori 自己继续监听回环。免费模型由所选通道的上游提供，真实聊天切换前需确认对应的数据流向。

## 可选：由 DSH SDK 运行聊天

网关开启后，双击 `Start-Mori-DSH-SDK.cmd`，或运行 `Start-Mori-DSH.cmd --sdk`。仍使用同一份模型列表和令牌；区别是 Mori 调用 [DSH 官方 SDK 线路协议](https://github.com/deepseek-ai/deepseek-harness/blob/master/packages/sdk/protocol/README.md)，由 DSH 生成这一轮回复，再经 Our Free Model 网关请求模型。

当前 Windows 启动器默认复用这台机器上已有的 `E:/node.js/node.exe` 和 `E:/deepseek-harness/apps/cli/lib/bin.js`；其他电脑用 `HABITAT_DSH_SDK_NODE` 和 `HABITAT_DSH_SDK_CLI` 指定绝对路径，也可用 `HABITAT_DSH_SDK_BIN` 指定独立 CLI。只选一种方式。SDK 模式与普通网关模式共用 Mori 的浏览器、安卓和数据库；不需要重新打包客户端。

每轮使用临时 Harness home 和新 SDK 会话，由 Mori 的 SQLite 提供上下文。启动前检查组合配置，只允许已知 SDK 组件，并关闭 shell、文件编辑和相应本机访问组件。SDK 失败会提示错误，需要时可重新用普通 DSH 启动器，不自动回退到其他模型。附件继续由 Mori 验证和发送。

## 行为与边界

- `HABITAT_AI_PROVIDER=dsh-ofm` 只接受回环 `/v1` 地址、明确指定模型 ID，并使用专用 `HABITAT_DSH_OFM_KEY`。参考 `.env.example`。它不会从原有 DeepSeek 配置借密钥。
- 网关地址在本机，推理仍可能走外部模型；Mori 将它视为云端。离线模式停用该路由，附件目录文件名默认不送给模型。用户说出明确文件名时由后端本地匹配；只有主动设置 `HABITAT_MOBILE_SHARE_NAMES=1` 才启用整份候选目录的模型选择。
- 普通模式直接调用网关；SDK 模式使用受限 DSH 会话，不挂编码工具、技能或桌面 profile。
- [插件上游仓库](https://github.com/Ebony-Vinyl/dsh-our-free-model)说明了兼容协议，也区分了 scoped 官方包和第三方裸名包。本次没有替换现有安装。
