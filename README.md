# 大肥鱼 · Cyber Habitat

一个能在安卓手机上聊天、记住约定、接收文件和跟进任务的 AI 角色。Mori 负责手机界面，Python 服务负责模型、记忆和工作记录。你可以先用本地演示体验，再按需接入模型和插件。

**Android 0.3.11 · 版本码 21**　[先看移交与运行指南](docs/release/0.3.11.md)　[手机配置](android/README.md)　[接口说明](docs/service-api.md)　[开发交接](AI_HANDOFF.md)

<p>
<img src="docs/release/welcome.png" width="29%" alt="角色主界面">
<img src="docs/release/chat.png" width="29%" alt="六条对话">
<img src="docs/release/compact.png" width="29%" alt="缩屏后仍保留最后一条消息">
</p>

*MuMu 模拟器截图，聊天内容为界面测试样例。*

### 你可以从这里开始

- **先看角色**　Android 端可先逛逛。私人对话需要自己的 HTTPS 服务地址和手机令牌。
- **本地开发**　使用 Python 3.11+，Windows 可双击 [Start-Mori.cmd](Start-Mori.cmd) 启动本机服务。
- **继续开发**　Android 代码在 [android](android)，模拟核心和模型适配在 [src/cyber_habitat](src/cyber_habitat)。[集成目录](integrations) 和 [脚本](scripts) 包含可选扩展。
- **核对版本**　下方按原顺序保留项目演进记录。早期规划和示例版本不代表当前发布情况。

---

## 项目沿革

Cyber Habitat is a local-first simulation core for a persistent digital world. The World Director is the single authority for action policy, scheduled events, and state changes. Sprint 0 has a working local loop: a resident submits an action, deterministic safety rules allow or block it, the mock runtime changes state, and SQLite records the outcome.

## Current product direction (updated 2026-11-17)

### 工作能力优先（2026-12-17）

群聊延后。Mori 的近期目标是让用户从私聊发起一件工作，看到提案和产物，再决定是否应用。聊天和语音入口继续用于提要求、确认和接收结果。

1. **角色与提示词。** 实现首个可验收任务「帮我创建一个擅长整理资料的角色」。Mori 生成可编辑的角色卡与提示词，用户确认后写入角色库，随后可打开新角色独立聊天。修改已有角色展示前后差异，并保留上一版。验收包括取消、重复提交、重开后查看和撤销。
2. **附件工作。** 从用户主动交给 Mori 的文件开始，支持摘要、整理和生成结果，产物作为聊天附件返回。Android 在同一张卡片预览、保存和打开。记录输入、处理状态和产物，便于失败后重试。
3. **DSH 与项目修改。** 在指定项目目录运行明确授权的工作，展示计划、改动和验证结果。优先使用可直接更新的角色配置和主题。涉及应用代码时，从项目生成构建和签名后的 APK，沿用已存在的更新入口。

**模型验收。** 先跑通本机 DSH OFM 网关的真实模型回复，继续验证普通聊天、结构化角色提案和附件。保留现有的 DeepSeek 与离线模型入口。启用哪种模型由用户可见的配置决定；模型连接失败时，任务保留原输入和状态，便于重试。

The primary product is now a polished Android desk pet and chat companion. Mori should feel vivid and human through conversation, memory, expression, motion, and restraint. Routine autonomous world activity is optional and no longer a first-release gate. A native Android shell is needed for a pet that can float above other apps; the existing web UI remains a development surface. QQ is a deferred optional channel. See [the current Android pet plan](docs/android-pet-plan.md), including the open-source reference and its asset-license boundary. Earlier autonomy-first and QQ-first roadmap sections below are historical and superseded where they conflict with this plan.

The local browser prototype now puts Mori and the conversation first. It uses an original whale-girl illustration, a dedicated chat panel with a daisyUI-derived bubble layout, and interaction states for greeting, listening, thinking, speaking, and low energy. Attribution is in [Third Party Notices](THIRD_PARTY_NOTICES.md). Her displayed name, numerical state, last recorded intention, and last answer come from the existing API; an old intention is labeled as an old intention, not a current activity. This is a phone-sized **browser preview**, not an APK or an Android system overlay. The current service binds to loopback and has no user authentication, so do not publish port 8765 for phone access. Android SDK/Gradle and an attached device were not present on the development machine when this slice was built. The next gate is a native Android client, secure phone connection, then APK and device validation.

**社区大肥鱼动画预览（本机、非商业）**：在项目目录运行 `python -X utf8 scripts/fetch_whale_preview.py`，启动服务后打开首页。待机呼吸、点击打招呼、等待回复和低精力会用不同的动作。切换时保留上一段画面，等新视频有帧可播再淡入。设置 → 桌宠外观可切回 Mori 插画。素材未下载或无法播放时会自动显示插画。动画来自 [dsh-pet](https://github.com/PC2005-cloud/dsh-pet)，署名和非商业授权见 [Third Party Notices](THIRD_PARTY_NOTICES.md)。浏览器只向本机服务读取这些视频；素材不进 Git 或 Python 安装包。

**fish-house 原版素材预览**：从 [fish-house](https://github.com/jiuchai/fish-house) 的提交 `a3245661ea5bc659fb8656f4ddd21002eed6c26e` 取得 `assets/default_theme.zip`，运行 `python -X utf8 scripts/import_fish_house_preview.py <压缩包路径>`，然后用浏览器打开 `work/fish-house-preview/index.html`。页面可独立播放两条动作链，不需要 AstrBot、Mori 服务或模型。视频只供本地预览，未确认单独素材授权，不随仓库分发。

Mori's dialogue prompt and model parameters are tracked in [the dialogue design notes](docs/mori-dialogue-design.md). One small real-model iteration tested repeated questions with disposable local data: the final sampled sequence avoided unrecorded physical activity and repeated follow-up questions, while the style still needs user review and wider comparison. The browser offers user-controlled saved memories: you can add, review, correct, and delete up to 20 short notes per resident; saved notes are sent with future chats to the connected model. Automatic memory extraction remains future work.

**两人小屋**：独立的双人文字房间，启动 `Start-Duo.cmd` 获取两个座位的邀请。异地使用走私人 HTTPS 入口，原有的 Mori 服务保持本机使用。详见 [两人小屋说明](docs/two-person-room.md)。

**离线体验**：启动 Mori 后打开「设置 → 模型连接 → 离线模式」。动作、聊天历史和备忘继续使用本机服务；云端模型与 QQ 暂停，已有的自动回合停止。本机模型若已配置仍可聊天；没有可用模型时，草稿存在当前浏览器，恢复连接也不会自动发送。开关随服务进程重启重置；如需每次冷启动即离线，在启动前设置 `HABITAT_OFFLINE=1`。配置本机模型需要先启动兼容服务，再用 `HABITAT_AI_BASE_URL` 和 `HABITAT_AI_MODEL` 指向它，见 `.env.example`。

**Android 私测原型**：新增原生离线首页、手机本地备忘与 APK 导入更新入口。[安卓构建与升级说明](android/README.md)包含两个递增版本的构建方法，以及检查新功能和旧备忘的真机流程。

**安卓版聊天附件**：手机可通过私有 HTTPS 接入一个指定角色。大肥鱼从单独投递目录选文件，消息原位显示预览、下载、打开或更新按钮。配置入口与范围见 [Android 手册](android/README.md#开启私人手机聊天)。

**用 DSH 的 Our Free Model**：开启 DSH 本机网关后用 `Start-Mori-DSH.cmd` 选择模型。Mori 将它作为云端代理，安卓无需更新。可选 `Start-Mori-DSH-SDK.cmd` 通过 DSH 会话生成回复。见 [接法与离线行为](docs/dsh-ofm.md)。

**安卓语音和本地模型**：聊天新增即时转写与回复朗读；`Start-Mori-Local.cmd` 管理本机 KoboldCpp，并通过隔离 DSH SDK 生成回复。见 [语音与本机推理](docs/voice-local-model.md)。

**Mori 0.1.4**：桌宠和聊天合并到首页。大肥鱼跟随倾听、思考和朗读切换姿态，手机可以先显示上次同步的最近聊天。勾选连续语音后可在回复朗读结束后接着说，也可以主动打断朗读。见 [安卓版操作与验收](android/README.md#014-桌宠首页和连续语音)。

## Quick start

Requires Python 3.11+; the core uses only the standard library.

```powershell
cd work/cyber-habitat
$env:PYTHONPATH = "src"
python -m cyber_habitat --db data/world.sqlite3 serve
# Open http://127.0.0.1:8765/ to see Mori and chat. World controls are under More settings.
# In another terminal:
Invoke-RestMethod http://127.0.0.1:8765/healthz
Invoke-RestMethod -Method Post -Uri http://127.0.0.1:8765/residents -ContentType 'application/json' -Body '{"id":"mori","name":"Mori"}'
Invoke-RestMethod -Method Post -Uri http://127.0.0.1:8765/residents/mori/actions -ContentType 'application/json' -Body '{"kind":"learn"}'
Invoke-RestMethod http://127.0.0.1:8765/residents
Invoke-RestMethod http://127.0.0.1:8765/events
```

Run the demo and unit tests with:

```powershell
python -m cyber_habitat --db data/demo.sqlite3 --seed 7 demo
python -m unittest discover -s tests -v
```

The demo creates a resident, accepts a harmless action, blocks a hazardous action, and emits a scheduled event. Re-running with the same seed makes random event selection reproducible. The database is local and can be removed to reset the demo world.

## Current status: first AI resident verified locally and on a test ECS

- Resident identity, needs, and a small action vocabulary.
- World Director as the single policy and event-scheduling point.
- SQLite append-only event records.
- Mock runtime for repeatable local runs.
- DSH integration seam documented; no fictional DSH runtime API is assumed.
- Local HTTP service with health/readiness, resident create/read, action submission, and event query routes.
- Local browser page for resident creation, state, actions, recent events, and manual world turns. Rule turns choose actions through a fixed Mock policy; AI turns and dialogue require a configured model.
- First AI resident path: persona and current state prompt, persistent recent conversation, direct DeepSeek connection, AI action proposals validated by World Director, and clear connection status in the browser. A real DeepSeek dialogue and AI turn have been verified locally and on the isolated test ECS; see the [local acceptance record](docs/first-ai-resident-acceptance.md) and [server acceptance record](docs/server-acceptance-2026-10-26.md).
- Opt-in autonomous life: Mori can choose an action on a timed local schedule, based on state, recent conversation, and world events. The browser shows the selected resident, interval, daily API cap, next run, and pause control. It is disabled after every service restart.
- QQ mobile interaction: Compose includes an optional NapCat service behind the `qq` profile. It uses a private service network, persistent QQ/config volumes, a loopback-only WebUI port, and the OneBot v11 adapter. See [Linux QQ bridge setup](docs/qq-onebot-bridge.md).
- Resident state and state-changing action events persist in SQLite; the service reloads resident state after restart.
- External DSH bundle provides resident listing, event queries, and action submission through the conversation tool UI.
- Docker Compose and Dockerfile have been built and run on the isolated Alibaba Cloud Linux test ECS. The service is healthy and remains bound to server loopback.

The standard-library unit and HTTP integration suite passed 28 tests covering conversation persistence, a local fake-model HTTP exchange, AI action blocking, and in-memory key handling. The DSH HTTP client passed 4 Node tests. The container build and live service were verified on the test ECS.

The DSH bundle was installed into a disposable `DSH_HOME` under `work/`; DSH's config dump included the bundle, and its web process started without plugin load errors. A model-driven tool call was not exercised because that would require configuring an LLM account in the isolated profile.

The service listens on loopback by default. Compose binds the browser service and NapCat WebUI to host loopback; NapCat's OneBot port is private to the Compose network. There is no authentication on the browser service yet; do not expose it to a LAN or the internet. The test ECS is not a production migration. NapCat is now running, but its OneBot HTTP Server/Client setup, bot-account QR login, secure local tunnel, and phone QQ round trip remain unverified. Alibaba Cloud Session Manager must be enabled by the account holder before the protected tunnel can be opened.

### Connect DeepSeek to Mori

Start the service and open its local browser page. DeepSeek's current [official API guide](https://api-docs.deepseek.com/guides/search_fetch) lists `https://api.deepseek.com` and `deepseek-flash`; these are the service defaults. Enter your DeepSeek API key in the page's password field and click **Connect DeepSeek**. With **保存到本机配置** selected, it is stored as plain text in the local, Git-ignored `.env` and automatically loaded after restart. In the Compose deployment it is stored in `/app/data/.env`, inside the persistent data volume. The page can also remove that saved key. The status endpoint and browser never return the key. Clicking **Send** or **AI Advance Day** sends the message, recent conversation, and relevant resident state to DeepSeek. No model call occurs when the key is absent.

You may instead set `DEEPSEEK_API_KEY` or `HABITAT_AI_API_KEY` in the service process environment. Do not paste the key into chat or commit it. Automated tests use a fake local model and mocked requests; a separate manual acceptance check used the real DeepSeek API.

### Alternative local model

Set these variables in the shell that starts `serve` (the URL is an example of a local OpenAI-compatible server; no such server is installed or running here):

```powershell
$env:HABITAT_AI_BASE_URL = 'http://127.0.0.1:11434/v1'
$env:HABITAT_AI_MODEL = 'your-installed-model'
# For a provider requiring a key, set HABITAT_AI_API_KEY in the shell, never in a tracked file.
python -m cyber_habitat --db data/world.sqlite3 serve
```

For other remote providers, use an HTTPS base URL and a process environment API key. The existing DSH desktop profile is not automatically shared with this standalone service.

## Local API

See [service API contract](docs/service-api.md) for routes, request fields, limits, and response codes. Every action passes through World Director rules. `attack` is accepted as a known action kind so the Director can record and deny it; unknown kinds are rejected before dispatch.

## Initial development plan (historical phases)

Work proceeds locally on Windows/WSL2, under Git, with the existing DSH source checkout used for reference. Server deployment comes only after the local service and integration pass acceptance checks. Do not modify the DSH checkout or any production server as part of local development. The more complete current product goals and roadmap below supersede any older phase wording in this historical table.

| Phase | Work | Acceptance |
|---|---|---|
| Sprint 0 — simulation core | Resident model, World Director rules and seeded events, SQLite event log, mock runtime, CLI demo | Unit tests pass; demo records resident creation, allowed action, random event, and blocked harmful action |
| Sprint 1 — usable local service | Resident persistence, loopback HTTP API, action and event queries, input validation, health/readiness, SQLite schema version | 8 unit/integration tests pass, including restart recovery; Compose is validated on the isolated test ECS |
| Sprint 2 — DSH desktop plugin | Separate installable DSH bundle/profile plugin using the real plugin contract in `E:\deepseek-harness`; its tools call the local Cyber Habitat service | Bundle install, config composition, and web startup verified in an isolated profile; actual model-driven tool call and returned state still need a configured model |
| Sprint 3 — first AI resident, then richer simulation | Persona, persistent conversation, model proposals with deterministic validation and audit records; later relationships and event controls | Real DeepSeek conversation and a validated AI action pass locally and on the test ECS; timed autonomy remains opt-in |
| Sprint 4 — deployment readiness | Container build, persistent storage, health checks, backup/restore procedure, secrets and network configuration review | Image build, persistent resident state, DeepSeek dialogue, AI turn, and health checks pass on the isolated test ECS; backup/restore and phone access remain open |

Each sprint should update tests and docs alongside behavior. Keep the deterministic mock runtime available for offline development. Treat the existing DSH checkout at `E:\deepseek-harness` (commit `d347e703`) as read-only reference until an integration package is developed separately.

## Configuration

Copy `.env.example` to `.env` only when needed. The sample contains no secrets. The CLI accepts `--db` and `--seed`; the service also reads `HABITAT_HOST`, `HABITAT_PORT`, `DATABASE_PATH`, and `WORLD_RANDOM_EVENT_CHANCE`.

## Data and safety

Events are stored in the selected SQLite database. The service accepts loopback HTTP requests. When DeepSeek is configured, an explicit conversation, AI turn, or opted-in scheduled turn sends the user's message, recent conversation, and relevant resident state to DeepSeek. The API key is stored in the ignored local `.env` or, for the test ECS, the private persistent data volume; never commit or log it. Do not put secrets into world events or action details. Back up the database before manually editing it.

## Layout

- `src/cyber_habitat/`: domain model, director, event store, mock runtime, CLI.
- `tests/`: standard-library unit and loop tests.
- `docs/`: architecture decision, reuse audit, and core interface contract.
- `integrations/dsh-plugin/`: external DSH bundle for resident/event queries and action submission.
- `compose.yaml` and `Dockerfile`: built and health-checked on the isolated test ECS; see the server acceptance record for the exact boundary.
- Git: local repository on `main`, tracking `origin/main` at `https://github.com/breeze-wind/ds_fatfish_town.git`; use small commits at completed milestones and push to that repository only. The first successful push (all 21 commits) landed on 2026-10-26. On this Windows machine plain `git push`/`fetch` to `github.com` hung because the server negotiates HTTP/2 while the connection stalls; the repo-local setting `git config http.version HTTP/1.1` makes fetches and pushes work. Keep it local, not in tracked files.

## Product north star and user requirements

This section consolidates decisions and observations from the project conversation so a new AI can take over without asking the user to repeat settled requirements.

### The experience to build

Cyber Habitat should feel like a small, persistent place with actual inhabitants. A user can visit the browser or write from a phone, but Mori should not need the user to repeatedly ask what he is doing. The resident should usually choose a sensible next activity on his own, take it, and leave a trace that the user can observe later. Sometimes the most appropriate choice is quiet rest; autonomy does not mean producing a new message or spectacle every minute.

Mori is the first complete resident, not a temporary demo NPC. His identity and temperament should persist across restarts. He should have a short-term intention, needs that affect decisions, meaningful memories of prior conversations/events, and enough behavioral variety to avoid looping the same activity. His actions should be concrete in the world: creating something leaves an artifact or progress; exploring can discover a place/object; resting changes energy; socializing affects a relationship. Do not mark an action complete if no state or world fact changes.

The environment may produce visitors, artifacts, weather, and other events, but events need a measured cadence and relevance. The first live log showed repeated `创作`/`休息` outcomes and recurring visitor/discovery/weather messages. Treat that as a product bug to fix with cooldowns, event budgets, duplicate detection, and contextual selection—not as desired lively behavior. Conversation should also use recent memory to avoid repeating the same “闲逛/发呆” answer in adjacent exchanges.

### Confirmed choices

- **Autonomy first:** Mori should make most day-to-day decisions himself. Chat is an available relationship channel, not a command loop.
- **First resident first:** finish one relatively complete AI resident before multiplying residents or adding broad world systems.
- **DeepSeek direct connection:** the user agreed that explicit Send/AI Advance actions may send the relevant user message, recent chat, and resident state to DeepSeek. Keep model calls visible and bounded. Timed autonomy stays disabled by default and is opt-in.
- **Phone experience matters:** the user now prefers a dedicated Cyber Habitat app as the primary mobile experience. QQ private messages through NapCat and OneBot v11 remain an optional later integration.
- **DSH is the user's desktop GUI/source project:** the user has the DSH graphical application and remembers compiling its source. Inspect/reuse what is already installed; do not waste time downloading another duplicate or treat the GUI as a headless simulation engine. The DSH bundle is optional.
- **Linux is the server OS:** develop and verify locally first, then deploy through Docker Compose to an isolated Linux test ECS. Do not write code directly on production.
- **Work to closure:** do not stop at a plan or halfway implementation. Continue until the current slice runs and has evidence, unless a real account/login, cost, security, or production boundary requires the user's action. Report the exact dependency and preserve a resumable handoff.
- **GitHub handoff:** the user intends to send this repository to the `breeze-wind` GitHub account and have other AI agents continue. Push access to `breeze-wind/ds_fatfish_town` now works with the stored Git credential; continue committing and pushing there, and verify the remote after each push.

### What counts as a complete resident action

For each action, require an observable chain:

1. Mori's needs, current intention, memory, world context, and available opportunities lead to a proposed choice.
2. The choice has a short reason tied to his situation; if it is a model proposal, it is parsed as untrusted data.
3. World Director applies limits, cooldowns, safety rules, and world preconditions.
4. The runtime changes resident/world state (or records a meaningful no-op such as a deliberate pause).
5. SQLite records intention, decision, result, and any created artifact/event.
6. The UI and QQ path can show what happened without exposing internal credentials.

If any link is missing, document it as incomplete. Do not equate an `action.applied` event with satisfying the user experience unless the underlying world effect is present and durable.

## Expanded product roadmap and acceptance gates

Roadmap order is now Mori's independent life and the dedicated mobile app, followed by optional message channels. The QQ section below is retained as historical integration detail; it is not the next milestone.

### A. First resident quality: Mori can live without prompts

- Write Mori's stable persona as explicit, editable project data: voice, interests, boundaries, habits, dislikes, current personal aims, and what he does when tired or uncertain.
- Separate durable memories (identity and important user/relationship facts), episodic memories (specific past events/conversations), and short-lived context (recent turns and current scene). Add retrieval rules and a maximum context budget.
- Give each resident a current intention and a small goal stack. Reconsider goals when needs, obstacles, recent outcomes, or user contact materially change; do not ask the model to invent a fresh goal every scheduler tick.
- Have the World Director own simulated time, activity windows, action availability, energy costs, recovery, cooldowns, and random-event budgets.
- Make repeated-action control explicit: recent action history, per-action cooldown, consecutive-repeat threshold, and fallback to rest/observe/continue a goal. Ensure a model cannot avoid the cooldown by changing its reason string.
- Replace fake activity spam with a small number of purposeful scheduled turns. A turn may intentionally yield “no meaningful action yet”; persist why and do not call the API again immediately.
- Add quality checks for action fit, state usefulness, persona consistency, repetition, and whether dialogue acknowledges recent context.
- Acceptance: with no incoming messages, Mori independently makes a varied series of state-appropriate choices over multiple turns; every actual action has a durable effect; repeated turns do not flood the event feed; after restart Mori recalls relevant prior context.

### B. Deferred optional channel: phone QQ

- Complete the missing Session Manager account setting and use an encrypted local port forward to the NapCat WebUI; keep host binding at `127.0.0.1`.
- Log in to NapCat only by QR using the dedicated bot account. Never place its password in `.env`, scripts, prompts, logs, handoff, or GitHub.
- Configure OneBot HTTP Server at container port `5700` and an HTTP Client callback to the service. Use distinct inbound/outbound tokens and persist NapCat's own config volume.
- Restrict inbound event handling to private text messages from the configured phone sender. Reject groups, other senders, self messages, duplicate event IDs, invalid tokens, and malformed payloads.
- Send inbound text through the same Mori conversation/memory service used by the browser and send the answer back through OneBot; record channel and event IDs for traceability without logging secrets.
- Acceptance: send a real short private message from the phone, observe a single correlated event, Mori's answer returns to the same QQ conversation, and browser history shows the same dialogue. Restart both containers and repeat to verify persistence.

### C. Shared world and interaction clarity

- Show resident intention, status/needs, current location/activity, recent memory-derived explanation, and a readable timeline.
- Let a human message interrupt respectfully: preserve current goals where appropriate, update the plan when the message is important, and resume autonomous life after the conversation.
- Give random events rate limits and persistent identities. Prevent duplicate visitors/finds/weather within a window; ensure world events do not falsely claim a human or external system acted.
- Make visitor/ambient events influence the resident only through documented world facts; don't flood Mori's private timeline with world noise.
- Later add rooms/places, created artifacts, found objects, relationships, and multiple residents only when a resident behavior can use them and the user can observe the result.

### D. Test ECS safety and eventual production readiness

- Current isolated test path: `/opt/cyber-habitat-test-20261025` on Alibaba Cloud Linux 3. It has the base service and NapCat running; OneBot integration reports configured, but QQ login/HTTP connections/round trip are not done.
- Keep web UI `127.0.0.1:8765`, NapCat WebUI `127.0.0.1:6099`, and OneBot `5700` private to the Docker network. Do not open a security-group port as a shortcut.
- Before any production use, add authentication, explicit authorization, rate limits, backup/restore drills, persistent-volume lifecycle, image pinning, log redaction, upgrade/rollback, and clear model cost limits.
- Never call this test ECS “production,” and never transfer live user content to another host/model without the user's established data-flow consent.

### E. Optional DSH integration

The existing checkout was identified at `E:\deepseek-harness` with commit `d347e703908d0406b7a7ef80e3a0e594d86b2215`; a packaged desktop app exists under `E:\dsh`. The local DSH bundle was installed in a disposable profile and the web process started. Preserve these as an optional integration point, not a runtime dependency. A future agent may test a model-driven tool invocation only with an appropriately configured isolated profile. Don't copy DSH `node_modules` or `.dsh-build` into this repository.

## Multi-AI collaboration quick contract

This is the short version of the repo-level rules in `AGENTS.md`:

1. At every task start, read the project guidance and `AI_HANDOFF.md`, inspect `git status`, then attempt `git fetch --all --prune` and integrate the latest branch without discarding local work.
2. Make the smallest complete vertical change. Prefer independent branches/worktrees if multiple agents work at once; coordinate ownership before editing shared core contracts.
3. Decide ordinary implementation disagreements from the accepted architecture and user decisions. If a disagreement changes product behavior, data sharing, identity/security, cost, public exposure, production operation, or no constraint resolves it, ask the user and pause only that dependent action.
4. If you modify code another AI owned or introduced, append a dated entry to `AI_CHANGE_NOTICE.md` naming that code and the reason, behavior/API effects, tests, and next owner. Do not silently overwrite another agent's work.
5. Before marking a task done, run relevant tests, inspect the diff and secret exposure, commit the finished slice, attempt a timely GitHub push to the correct account, and update `AI_HANDOFF.md` with exact evidence and next actions.
6. If GitHub is unavailable or authenticated as the wrong identity, do not push elsewhere. Preserve commits locally and state precisely what account/permission is needed.

The handoff must make it possible for a new AI to act on the next step without re-reading the entire conversation or asking the user to repeat settled preferences.

## 手机聊天的免费优先策略

Linux 手机后端仅在挂载 /data/mori-free.sock 且配置 DeepSeek 官方接口时启用。每次模型调用先把消息和上下文交给 OFM 的 kilo-auto/free，可能由不同第三方处理。6 秒内未收到完整文本或请求失败时，改用 DeepSeek，可能产生 API 费用。上游可能继续处理超时请求。结构化任务和最终回复分别计时。离线模式禁用两条云端路线。Windows 本机独立使用 Start-Mori-Local.cmd --direct。

部署时将 scripts/free_bridge.py 安装到 /opt/mori_free_bridge.py，按实际数据挂载修改 scripts/mori-free.socket 的 ListenStream，将两个 mori-free 单元放入 /etc/systemd/system，执行 systemctl daemon-reload 和 systemctl enable --now mori-free.socket。需要已有 mori-ofm 用户和回环网关。执行 systemctl disable --now mori-free.socket 可恢复 DeepSeek 单路。

## 后台论文简报

在手机聊天发送「论文简报：visual odometry」或「查论文 SLAM」。冒号或空格后写 1 至 180 字公开关键词。关键词会发给 Crossref，前十条题录的标题会交给当前模型整理。Word 附 DOI，未读取论文全文。模型不可用时只交付题录。离线模式禁用此任务。

可以退出手机，稍后重新加载聊天查看进度或下载附件。单进程同时处理一份任务，运行中重启服务会中断，完成后写入聊天数据库。需要可写的手机附件目录。

## 手机开发工具

发送「开发帮助」查看格式。开发任务与论文简报共用一个后台工作线程，重新加载聊天查看结果。

- 写程序 写一个倒计时脚本。返回 .py，仅检查 Python 语法，不执行生成的代码。
- 开发自己 research.py 把检索数量改为5。当前模型会收到指定模块的完整源码和需求。仅支持 development.py、research.py、runtime.py、domain.py、autonomy.py。仅对公开源码使用，私有改动须先检查敏感信息。返回单处替换的统一差异补丁。审查后在对应版本执行 git apply --check 文件名，再应用并运行测试。不会自动上线。
- 创建技能 周报 按进度和风险整理笔记。预览提示词后发送「启用技能 草稿编号」。同名更新保留最近十版。发送「使用技能 周报 今天完成测试」获取文本附件。「技能列表」查看名称，「回退技能 周报」恢复前版或停用最后一版。技能仅处理文本，保存在手机附件目录隐藏子目录 .skills，所有共用手机令牌的用户共享。

## 0.2.1 双角色

生活聊天保留免费优先。工作台、论文整理、代码和技能通过独立工作配置直连已配置的 DeepSeek，可能计费。工作模式温度 0.25，输出上限 4096 tokens。可用 HABITAT_WORK_MODEL 指定账户可用的模型名。输入「工作 分析方案」直接进入工作模式。「帮我」「请分析」等开头的请求允许生活助手转交文本分析，工作助手只接收当前要求和简短建议。输入「调整性格 聊天简洁」生成风格草稿，按回复启用，发送「回退技能 生活风格」撤回。共享令牌共用同一偏好。

## 电脑开发节点 · 0.2.2

手机设置沿用 HTTPS 地址。开发者使用独立随机令牌，不能把它发在聊天消息里。服务只保存该令牌的 SHA256 十六进制摘要，位置为手机附件目录下 .node/owner.sha256。普通令牌只可用原有聊天和工作功能。开发任务与普通聊天记录隔离，已签名下载链接有效 30 分钟，获得链接者可下载。

1. Windows 安装 Codex CLI 并用自己的账号登录。配置 MORI_NODE_SSH 为有权使用该专用容器的 SSH 目标、MORI_NODE_PORT 为端口。确认主机指纹后运行 python -X utf8 scripts/mori_node.py。凭据留在电脑，服务端不需要 Codex 登录。当前脚本使用已有手机容器名称，迁移时同步修改 REMOTE。
2. 工作台选择电脑开发，或发送「电脑开发 写一个计时脚本」。发送「电脑开发 research.py 把检索数量改为 5」可针对已提交版本的单个 Python 模块生成补丁。只把指定模块和需求交给本机 Codex。使用只读模式，生成内容不执行。脚本检查编译，补丁额外执行 git apply --check。
3. 发送「开发进度」「追加要求 2 加入示例」「取消开发 2」「重试开发 2」「批准交付 2」。编号按实际替换。批准后收到 .py 或 .patch 文件，未自动安装、合并或发布。预览最多 700 字，使用前审阅完整文件。
4. 节点空闲约每 25 秒取一次任务。电脑离线时 SQLite 保存排队任务，节点重启后继续。领取后十分钟内未交付可重新领取，可能重复消耗额度。追加要求或取消会使旧结果失效，已开始的调用可能继续。发送开发进度显示最近十项。停止时在 work/node 下创建 stop 文件，当前调用完成后退出。

## 直接说需求

手机聊天支持自然语言分流。可以说「给我写个脚本」，等追问后说「把文本按行去重」。说「帮我制定一份复习计划」会走工作助手，「帮我找几篇关于 visual odometry 的论文」会把公开检索词发给 Crossref。「以后说话简短些」生成待确认的风格草稿。工作任务可能产生模型费用。复杂模糊表达由聊天模型建议任务类型，服务端限制可调用的功能。模型不能代为审批、启用、撤销或操作电脑。明确说「让 Codex 帮我写个工具」需独立开发令牌。保留工作台作为手动入口。

## 0.3.2 大肥鱼的动态

聊天顶部可查看后台阶段。开发令牌可查看电脑签到、任务状态和下一步。点「持续监控这项任务」，或说「帮我盯着2号任务」。服务器在任务事件写入时同步更新监控，即使手机退出仍记录。待审批等用户决定，交付、失败或取消后结束。停止监控不取消开发。前台刷新和重新连接时可查状态，未提供关屏推送。签到来自节点领取请求，执行长任务时可能暂停，不能据此确定离线。构建参数 moriVersionCode=12、moriVersionName=0.3.2。

## Android 0.3.5

轻点顶部「大肥鱼」或打开设置里的「聊天外观」，选择月光紫、薄荷海、落日粉，可关闭星光、水面与消息动效。偏好保存在本机。首次使用点「先逛逛」再点「看看对话示例」可试读，动态面板提供示例任务。示例均为本地演示，不会提交任务。构建参数 moriVersionCode=15、moriVersionName=0.3.5。

## Android 0.3.6

麦克风 → 语音选项 → 试听内置中文声音。播放后本机用 Vosk 识别合成音频。测试麦克风和识别只显示结果，不会发送。正常语音回合将识别文本发给聊天服务，优先内置朗读，长回复最多读前 400 字。系统识别可能联网，仅在勾选后尝试。

构建使用 moriVersionCode=16、moriVersionName=0.3.6。手机加 -PmoriArm64=true，模拟器使用通用包。在原有 work/asr 依赖之外，从 k2-fsa/sherpa-onnx 的 GitHub Releases 下载 v1.12.14 的 sherpa-onnx-1.12.14.aar 和 tts-models 的 vits-icefall-zh-aishell3.tar.bz2 到 work/asr 并在该目录解压模型。SHA256 依次为 5A629A899888CB2760E245D9D5340858B15591AEE7FA13644CF57199FF2829B9 和 AB468DB3A3308CDD861495E0DB2F25D79418A0C00639F74944C7CDF5DD8C6EC1。

## 手机通过 Slack 指挥本机 Codex

1. 在 https://api.slack.com/apps 选择 Create New App → From a manifest，选自己的工作区，粘贴 docs/slack-app.json 的完整 JSON。确认应用仅订阅机器人私信，权限为 im:history 和 chat:write。
2. 在 Basic Information → App-Level Tokens 创建带 connections:write 的令牌。在 Install App 安装到工作区，去 OAuth & Permissions 找 Bot User OAuth Token。
3. Windows 使用 Python 3.11+、Git 和已登录的 Codex CLI。双击 Start-Slack.cmd，核对个人资料中的成员 ID，依次输入 xapp 和 xoxb 令牌。输入隐藏，连接成功后由 Windows DPAPI 按当前用户加密保存在 %LOCALAPPDATA%\MoriSlack\login.dpapi。下次自动读取。同一 Windows 用户下的程序仍可能解密。保持电脑在线和窗口开启。不要把令牌发进聊天。
4. 私信 Mori Codex 发送「进度」，再尝试「开发 给测试目录补一条单元测试」。同一线程继续用「开发 」前缀，沿用文件副本，每次是新的 Codex 会话。仅接受配置成员的纯文本私信，忙时拒绝新任务，单次限时 20 分钟。
5. 工作目录在 %LOCALAPPDATA%\MoriSlack 下，任务编号对应目录中的 source 是本机 HEAD 的已提交文件副本，不含未跟踪模型或构建工具。revision 记录基线，last.txt 和 run.log 为本机结果，注意保护。文件变化数排除缓存、构建目录和符号链接。自行检查后合并。手机消息会交给 Codex，结果摘要回传 Slack，敏感词过滤不保证拦截所有隐私信息。仅使用可信工作区，勿提交敏感任务。

### Slack 自检

机器人私信中的普通用户指令仍然使用「开发 」前缀。ChatGPT 连接器代发的带应用标记的消息仅支持独立发送「语音自检」，会执行固定的只读源码检查。不会从代发消息提取自定义任务。修改桥接后需要关闭旧窗口，再运行 Start-Slack.cmd。使用 Start-Slack.cmd --reset 重新配置，Start-Slack.cmd --forget 清除保存的配置。清除不会撤销 Slack 令牌或断开已启动的进程。

## Android 0.3.7 版本更新

首次手动安装 0.3.7 ARM64（versionCode 17），连接聊天后点右上角设置 → 检查更新。确认下载后校验大小、SHA-256、包名、签名和版本号。首次允许安装来源后，从设置 → 备忘、文件与版本更新 → 继续安装已选版本返回系统安装器。应用不静默安装。模拟器仍可手工选择通用包。

发布时使用同一签名和递增版本号。在 mobile-outbox 完整放入 Mori-X.Y.Z-arm64.apk（不超过 128 MiB），再原子发布隐藏文件 .android-release.json，包含 version 字符串 X.Y.Z、code 整数和 sha256 小写十六进制摘要。确认该文件对应的 APK 在附件目录的有效列表内。HTTPS 代理仅为 GET /mobile/chat?update=arm64 增加精确例外，保留 Authorization 请求头和完整路径。接口沿用聊天鉴权，下载地址有效期 30 分钟。

## Android 0.3.9 · 2026-12-22

连续发送最多 12 条（含当前请求）。气泡先显示，后台按顺序逐条等回复。中断时先刷新确认送达情况，再点恢复草稿。队列只在内存中，关闭进程会丢失未发内容。设置 → 聊天模型可选免费优先（已配置备用密钥时免费等待预算 2.5 秒）或直连 DeepSeek（API 计费）。手机模型可收到最近 24 条对话。下一轮界面优先优化长消息、深色背景对比度与键盘弹出时的可视区域。
