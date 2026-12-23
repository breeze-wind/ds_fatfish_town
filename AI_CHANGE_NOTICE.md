# AI Change Notice

This is the required special notice file for changes that replace, substantially rewrite, or take ownership of code created by another AI. Every later AI must read this file before editing shared code.

When applicable, append one entry per change. Do not erase or rewrite prior entries. Use file paths and commit IDs so the original owner and next agent can trace the change. If authorship is unclear, say `unknown`; do not invent an owner.

## Entry format

### YYYY-MM-DD — short change name

- Previous owner/source:
- Changed files:
- Why this changed:
- Behavior/API/data effects:
- Compatibility or migration notes:
- Validation performed and result:
- Original owner notified / next owner:
- Commit:

## Change ledger

Documentation updates and ordinary additive work should still be listed in `AI_HANDOFF.md`; add a ledger entry here whenever another AI's code is modified or superseded.

### 2026-11-17 — Mori browser home and chat guidance

- Previous owner/source: `unknown`; earlier agents wrote `src/cyber_habitat/habitat.html` and `src/cyber_habitat/ai.py`.
- Changed files: `src/cyber_habitat/habitat.html`, `src/cyber_habitat/ai.py`.
- Why this changed: user prioritized a vivid desk pet and chat over the world administration dashboard and repetitive autonomous activity.
- Behavior/API/data effects: mobile browser home now shows Mori, stored dialogue, real resident state, and interaction-linked animation; prompt guidance discourages repeated filler and claims of unrecorded activity. DeepSeek non-thinking chat temperature changes to 1.3; JSON actions stay at 0.7. No HTTP or SQLite schema change.
- Compatibility or migration notes: world/admin controls remain in expandable settings; no data migration. The original inline SVG is project-authored placeholder art, not third-party pet assets.
- Validation performed and result: 390×844 browser inspection; simulated UI message and page reload with a fake model and temporary SQLite database passed; Python suite result is recorded in `AI_HANDOFF.md`.
- Original owner notified / next owner: original owner unknown; next AI should read this ledger and continue native Android client and secure access.
- Commit: `e25884a` for the changed code and initial notice; follow-up handoff commit records the exact delivery state.

### 2026-11-17 — Ground Mori's activity replies in recorded actions

- Previous owner/source: `unknown` for the original service, store, and prompt code; the previous prompt edit was `e25884a` by this AI.
- Changed files: `src/cyber_habitat/ai.py`, `src/cyber_habitat/service.py`, `src/cyber_habitat/store.py`, and corresponding tests.
- Why this changed: real DeepSeek turns still invented unrecorded locations and actions and handled repeated activity questions mechanically.
- Behavior/API/data effects: chat prompt now includes only this resident's approved past actions and explicit absence of real-time world activity; repeated activity questions receive turn-specific grounding and anti-repetition guidance. No HTTP or SQLite schema change. The new store query is read-only.
- Compatibility or migration notes: no migration; old model-written chat remains in history as utterances, not verified world facts.
- Validation performed and result: 32 Python tests passed. Nine real-model calls on temporary test residents informed the revision; final three-turn sample avoided unrecorded physical actions and repeated question endings, but broader quality acceptance is still pending.
- Original owner notified / next owner: original owner unknown; next AI should read this ledger, compare multiple live runs, and obtain user feedback on tone.
- Commit: `c606b36` for the grounded-dialogue code and initial notice; follow-up handoff commit records final delivery status.

### 2026-11-17 — Add explicit saved resident memory

- Previous owner/source: `unknown` for the original store, service, browser UI, and prompt code; this AI made the preceding dialogue edits.
- Changed files: `src/cyber_habitat/store.py`, `src/cyber_habitat/service.py`, `src/cyber_habitat/ai.py`, `src/cyber_habitat/habitat.html`, tests, and API/product docs.
- Why this changed: the resident forgot important facts once they left the 12-message context window; inferred memory risked turning guesses into facts.
- Behavior/API/data effects: schema v4 adds user-saved resident memories; GET/POST/DELETE memory routes expose explicit add/list/remove, capped at 20 notes of 240 characters. Saved notes join future chat prompts only; memory events contain IDs, not note text. The UI discloses model sharing and that deletion does not erase original chat.
- Compatibility or migration notes: v1–v3 SQLite databases migrate to v4 on startup; no key or external data is moved. Delete is not secure erasure of old chat or provider copies.
- Validation performed and result: Python tests and browser UI smoke-test results are in the current `AI_HANDOFF.md`.
- Original owner notified / next owner: original owner unknown; next AI should implement edit/correction and provenance-aware candidate memories only after user feedback.
- Commit: `e6fabb4` for the saved-memory code and initial notice; follow-up handoff commit records final delivery status.

### 2026-11-18 — Add direct editing for saved resident memories

- Previous owner/source: `unknown` for the original SQLite store, HTTP memory routes, and browser memory panel; latest prior code milestone was `e6fabb4`.
- Changed files: `src/cyber_habitat/store.py`, `src/cyber_habitat/service.py`, `src/cyber_habitat/habitat.html`, `docs/service-api.md`, `README.md`, and `AI_HANDOFF.md`.
- Why this changed: users need to correct a saved fact in place when it becomes outdated or was phrased incorrectly.
- Behavior/API/data effects: adds `PUT /residents/{id}/memories/{memory_id}` with the existing 1–240 character validation; duplicate text returns `409`, missing memory returns `404`, and an unchanged value creates no event. Changed content creates `resident.memory_updated` with only the note ID; original `created_at` remains unchanged. The UI provides inline edit/save/cancel controls. No schema migration.
- Compatibility or migration notes: additive HTTP endpoint; existing SQLite data remains compatible. Future chats use the corrected text; prior chat messages and model-provider copies are not changed.
- Validation performed and result: `git diff --check` passed and the loopback service restarted with `/healthz` returning `ok`; the new edit/duplicate/delete flow was not yet exercised. No tests were added or run.
- Original owner notified / next owner: original owner unknown; next AI should perform the synthetic end-to-end flow after confirming the in-app browser/host networking path. Do not expose unauthenticated port 8765 beyond loopback.
- Commit: `e7f844c`.

### Whale-girl Mori browser redesign

- Previous owner/source: browser home from `e25884a`, memory controls from `e7f844c`, HTTP service owner unknown.
- Changed paths: `src/cyber_habitat/habitat.html`, `service.py`, `mori.webp` and package data. The user asked to replace the giant whale with a whale girl and look for a reusable open source UI.
- Effects: dashboard cards became a character stage and conversation panel. Existing element hooks for chat, memory and world controls are retained. Added a static illustration endpoint. No database migration.
- Attribution and delivery status are in `THIRD_PARTY_NOTICES.md` and `AI_HANDOFF.md`.

### 2026-11-19 — Play community whale-girl loops in the Mori preview

- Previous owner/source: Mori browser redesign in `d30b6dd`; earlier service and interaction code by prior project agents.
- Changed files: `src/cyber_habitat/habitat.html`, `src/cyber_habitat/service.py`; added `scripts/fetch_whale_preview.py` and attribution.
- Why this changed: user asked to try the community 大肥鱼 appearance after reviewing the generated illustration.
- Behavior/API/data effects: add four allowlisted loopback media paths; original illustration remains available. This changes the browser presentation only; no model, database or World Director changes.
- Compatibility or migration notes: original illustration is the fallback. The assets are optional, local and separately licensed.
- Validation performed and result: four transparent clips downloaded; local HTTP and Edge playback checks passed; see `AI_HANDOFF.md`.
- Original owner notified / next owner: next UI/Android agent should preserve attribution and avoid including noncommercial assets in production builds.
- Commit: `Preview the community whale-girl animations in Mori` (the commit containing this entry).

### 双人小屋

- Previous owner/source: the Mori home bar from `d30b6dd`.
- Changed files: `src/cyber_habitat/habitat.html` adds a link to the separate local room. `duo.py` and `duo.html` are new, and `pyproject.toml` packages the new page.
- Behavior/API/data effects: one two-seat room, JSON submission and polling; separate SQLite file, port and Python process. The main service database, APIs and animation code are untouched.
- Validation: staged diff whitespace and credential pattern checks. No runtime or off-device test run.
- Next owner: validate two clients under a private HTTPS origin; see `docs/two-person-room.md`.
- Commit: `Add a private two-person chat room` (this commit).

### 2026-11-20 — Crossfade Mori clips

- Previous owner/source: the community preview in commit `217c0bf`.
- Changed files: `src/cyber_habitat/habitat.html` and documentation.
- Reason and effect: retain the current frame until its replacement is ready, then crossfade instead of revealing the static art between videos. No API or data changes.
- Validation: staged whitespace and added secret-pattern checks; browser playback remains unverified.
- Next owner: inspect source clip framing if a scale change remains inside the animation.
- Commit: `Crossfade Mori action clips without flashing the fallback`.

### Mori offline mode

- Previous source: existing model provider, resident HTTP service and browser chat.
- Changed: `ai.py`, `service.py` and `habitat.html`; added `POST /ai/offline` and additive model status fields.
- Offline mode blocks cloud inference and QQ at the service; browser drafts do not alter stored conversation history. No SQLite migration.
- Validation: staged whitespace and secret-pattern review; runtime and disconnected-device checks remain open.
- Commit: `Add Mori offline mode and local chat drafts`.

### Android attachment files

- Previous source: Android updater in `324b888`.
- Changed: attachment panel and private FileProvider directory, internet permission, and shared installer entry in `MainActivity`. Existing manually selected files use the same verification path.
- Compatibility: no data migration or remote deployment; Android chat delivery remains open.
- Validation: staged diff review; see handoff for build status. Next owner: Android client integration.
- Commit: `Add Android attachment preview and download cards`.

### Android mobile chat with downloadable attachments

- Previous source: Android trial attachment cards in `8a2f766`; resident chat and SQLite store in the application core.
- Added a native chat view reusing attachment controls, authenticated mobile chat routes, signed file links with HTTP ranges, and SQLite v5 message attachment IDs. Existing browser responses retain their original shape. Cloud file-name catalog is explicit opt-in; only registered outbox items are eligible.
- Existing databases migrate on next start. DSH submission did not run because the Windows execution policy blocked the bridge script. No phone or server was changed.
- Commit: `Connect Android chat to Mori attachment delivery`.

### DSH Our Free Model model route

- Previous source: existing OpenAI-compatible model, mobile attachment selection and web connection status.
- Changes: dedicated `dsh-ofm` adapter configuration and local launcher. A loopback gateway is treated as a cloud route for model permission and attachment disclosure. No APK schema or storage change.
- No changes to installed DSH, current DeepSeek startup or deployment. Real gateway confirmation remains pending; see handoff.
- Commit: `Add DSH Our Free Model gateway adapter`.

### Isolated DSH SDK dialogue

- Previous source: the direct Our Free Model gateway adapter in `33a08c9`.
- Added an alternate SDK dialogue backend and launcher. The direct gateway, resident actions, Android API and SQLite are unchanged. The checked SDK profile has no shell, file editing, or external tool registrations.
- Validation: installed DSH CLI completed a synthetic chat against a loopback substitute, with zero advertised tools; no live model request.
- Commit: `Add isolated DSH SDK chat backend`.

### Android voice and local DSH mode

- Previous source: Android chat from `bfae294` and DSH SDK mode from `9d6378f`.
- Added native voice controls and explicit local SDK route using existing shared model/status APIs. Mobile replies expose additive engine metadata. No DB schema change, vendor-account modification, or production deployment.
- Validation: rebuilt and verified the signed debug APK and obtained a real local DSH→KoboldCpp→Qwen reply. Phone microphone and TTS remain unverified.
- Commit: `Add Android voice turns and local DSH inference`.

### 2026-12-17 — Android companion home and continuous voice

- Previous source: Android chat from `bfae294` and voice controls from `357a55c`.
- Changed files: `MainActivity.java`, `MobileChat.java`, and `VoiceChat.java` in the Android app. Added `PetPortrait.java`.
- The mobile home prioritizes the portrait, chat history and voice. Existing notes, settings, attachments and update tools remain accessible. The authenticated mobile API is compatible with the previous release.
- Validation: Gradle built 0.1.4, version code 5, and all 34 Python tests passed. Next maintainer should verify voice and upgrade on a physical Android phone.
- Commit: `Build Mori companion home and continuous voice`.

### 2026-12-17 — One-tap Android voice

- Previous source: the voice and mobile chat implementation from `ff57b25`. Changed `VoiceChat.java` and `MobileChat.java`.
- The primary mic button starts or advances a continuous session. A secondary menu provides one-shot voice and opt-in for network system speech. Ending voice does not discard a reply already requested. Backend contracts and connection preferences are compatible.
- Gradle built and verified the matching signed APK. All 34 Python regressions passed. Next maintainer should verify first-use permissions, audio interruption, and background behavior on a phone.
- Commit: `Simplify Android voice session controls`.

### 2026-12-17 — Standalone OFM launcher

- Previous source: the Windows plugin launcher in `33a08c9`. Added standalone OFM settings discovery and a synthetic, database-free probe in `scripts/run_mori_ofm.py`.
- The desktop configuration and existing SDK flag still work through the same launcher. Standalone settings always resolve to IPv4 loopback. No mobile API or database change.
- Validation: 34 existing Python tests passed, launcher config smoke checks passed, and the Mori model client received the expected synthetic marker through the isolated Linux ECS OFM service. Next owner should implement and verify the first role proposal workflow.
- Commit: `Prioritize Mori work workflows and verify standalone OFM`.

## 2026-12-17 · 4501b36 · mobile routing
Codex extended the prior Mori backend (8a3a0cc) in src/cyber_habitat/ai.py, README.md, scripts/free_bridge.py, scripts/mori-free* and tests/test_free.py. Skip TRAE at user request. Kilo free first via private socket, DeepSeek fallback per call, offline separate. No APK protocol change.
PYTHONPATH=src python -m unittest discover -s tests passed 38 tests (socket ResourceWarning). python scripts/run_mori_local.py --direct --probe passed on Windows. ECS mobile backend updated and restarted, root HTTP 200. Synthetic free reply 3.33s, simulated stall 6.01s then real DeepSeek success. Next agent should check handset latency and add route indicators. No handset test yet.

## 76e57e8 mobile research
Codex extended prior Mori service.py from 17a99db with research.py, tests/test_research.py and README instructions. Mobile chat accepts 论文简报：visual odometry, one in-memory job, reload to see result. No protocol change. python -m unittest discover -s tests passed 40 with a socket ResourceWarning. ECS temporary DB HTTP test downloaded 1452-byte DOCX with ten DOI URLs. Live backend deployed, homepage 200 and authenticated chat GET passed. No physical handset or summary quality verification. Next agent should persist pending jobs across backend restart and add Android progress polling.

## 79dc1ba mobile development
Codex extended prior 42a80ef service.py and research.py with development.py, README and tests/test_development.py. Authenticated chat can create Python artifacts, propose single replacements on five public modules and activate versioned text prompts. No generated code execution. python -m unittest discover -s tests passed 44 with socket ResourceWarning. ECS isolated model produced a 485 byte script, 472 byte patch changing rows to 5, and activated and used a temporary weekly skill. Live backend updated, help function and authenticated chat GET passed. Handset untested. Next agent should add isolated patch checks and task persistence.

## Android 0.2.0 · dc3e98f
Codex revised prior MainActivity, MobileChat, PetPortrait, manifest and android/README.md. Guided setup, preview, workspace drafts, polling and voice panel. Offline Gradle assembleDebug with moriVersionCode=7 moriVersionName=0.2.0 passed. MuMu 0 cold start, preview and task menu verified. Same signer as 0.1.5. ECS APK HTTPS download SHA256 matched 906700716D5AF7D5FDB24172F98C977AFFFCB95AAB74A9D3AFC102200FE80B00. Saved credential GET 200. Backend unchanged. Next agent test portrait phone keyboard, voice and polling with live tasks.

## 2f12610 Android 0.2.1 and worker routing
Codex updated prior e9cc3d8 Android voice/chat and backend ai/development/research/service. See git show for paths. python scripts/prepare_android_voice.py and Gradle assembleDebug passed. MuMu install and APK Vosk decoder verified on synthetic Mandarin, not live mic or TTS. python -m unittest discover -s tests passed 46 with socket warning. ECS isolated worker arithmetic, style activation and rollback passed. Backend deployed, chat 200, APK hash matched and HTTPS range 206. Next agent test real mic, TTS, delegation quality and long work output.

## e68f7b3 · 0.2.2 personal worker
Codex extended 6244643 mobile.py, service.py, Android MobileChat.java and README with node.py, scripts/mori_node.py and tests/test_node.py. 49 unittest cases passed (socket warning). ECS deployed after backup. Real HTTPS test ordinary token 403, owner queued square, Windows Codex completed, test job 1 approved and downloaded 31 bytes, compile passed. Separate local Codex research.py patch passed git apply --check. Gradle debug 9 / 0.2.2 installed and launched on MuMu. APK hash matched ECS. Manual Windows launchers, no login autostart. Next agent test physical phone and extend preview and isolated runtime testing. No generated code execution or deployment.

## 7d38b06 Android 0.3.1
Codex updated 6e7ad08 Android chat, build and activity with Cove.java, service.py and tests/test_download.py. Isolated file streaming with eight slots. 50 unittest cases passed with socket ResourceWarning. Deployed ECS chat returned 200 three times during stalled download. Gradle debug 11, MuMu landscape preview and APK signature verified, server hash matched. Next agent verify physical portrait and live task controls. GitHub fetch timed out twice.

## 46c2c34 · Natural task requests
Codex updated prior 7d38b06 service.py with intent.py, tests/test_intent.py and README. Replaced fixed delegation prefix with bounded suggestions and follow-up handling. 54 unittest tests passed. ECS temporary session clarified a script request, delivered .py and .txt and resumed casual chat. Live backend deployed, authenticated GET 200. No APK change. Next agent evaluate false triggers on conversational queries and context switches. GitHub fetch timed out.

## 9631e1b mobile activity
Codex extended ed1d55f node.py, service.py, MobileChat.java, README and tests/test_watch.py. Event-driven SQLite tracking for private developer tasks. 58 tests passed with socket warning. ECS updated, temporary task monitored through approval and delivery, heartbeat age 1s. Android debug 0.3.2 installed, MuMu preview panel opened. APK hash matched. Next agent test authenticated physical phone and add notification delivery. No OS push yet.

## cbccdff mobile timeline
Codex extended 9631e1b MobileChat.java, node.py and tests/test_watch.py. Show responsible party and last five transitions per job by insertion order with an SQLite index. 59 tests passed with a socket warning. ECS updated and isolated queue checked, HTTP 200. Debug 0.3.3 installed on MuMu and preview panel opened. APK hashes matched and HTTPS range returned 206. Next agent verify authenticated cards on physical phone and notifications. No OS push.

## Android 0.3.4
Codex updated the 9f7047d baseline in Cove.java, MainActivity.java and MobileChat.java. New dusk sky, compact tracking control, composer, message bubbles and system bar colors. Debug 14 built and installed over 13. Checked MuMu landscape and portrait preview and restored resolution. APK uploaded with matching SHA256. Next verify authenticated messages, files, large fonts and keyboard on a physical phone.

## 0.3.5 chat appearance
Codex extended 87d111e in Cove.java, MobileChat.java, PetPortrait.java and README. Local themes, optional ambient and message motion, mood cues, bottom-aligned short chats, preserved scroll on background refresh, preview samples and task timeline. Debug 15 built and installed in MuMu. Verified sample chat, task panel, appearance dialog, persistence and return to home. Resolution restored. Uploaded APK with matching SHA256. Next check authenticated long history during polling and voice mood cues on device. No server logic changed.

## 0.3.6 built-in voice
Codex extended 41dfb12 VoiceChat, LocalSpeech, app/build.gradle and README, added LocalReader. Offline TTS, playback to ASR self-test and separate mic test. Universal build on MuMu played and recognized synthetic Mandarin with transcription errors. No live mic capture or authenticated call tested. ARM64 file verified and uploaded separately due to 128 MiB catalog cap. Next verify physical phone, audio routing, continuous turns and improve ASR. Keep binary dependencies outside Git.

## Slack Socket Mode
Codex extended fafcdde README with a separate Start-Slack.cmd, docs/slack-app.json, scripts/slack_codex.py and tests/test_slack_codex.py. Local SDK in work/slack-lib. 62 tests passed outside restricted loopback. Simulated DM invoked real Windows Codex and verified one file by hash and content. No real Slack delivery yet. Next verify app installation, direct messages and thread replies. Never commit tokens, owner hint or task data.

## Slack connector diagnostic
Codex extended 8057baf scripts/slack_codex.py and tests/test_slack_codex.py. Owner-only fixed diagnostic for ChatGPT app events runs read-only. Four bridge tests passed. Manual connector relay of a real Slack message through Bridge to local Codex and back to original thread verified LocalSpeech and zero changes. Old running socket process does not reload code. Restart and verify automatic delivery with fresh credentials. Do not remove application-message filtering.

## 2026-12-20 846fad4 Slack login
Codex updated 66c011b Start-Slack.cmd, scripts/slack_codex.py, tests/test_slack_codex.py and README. Remember validated connections via per-user DPAPI, --reset and --forget. Python unittest discover -s tests passed 64 with resource warning. Temporary dummy credentials round-tripped, replaced and rejected on corruption. No live credentials migrated. Next verify first successful login and restart on user machine.

## 2026-12-20 a56db9b Android update
Codex extended 7a099b1 MainActivity.java, MobileChat.java, service.py, test_download.py and README. Debug ARM64 17 built, apksigner matched 16. Python unittest discover -s tests passed 65 with socket warning. Deployed to mobile ECS, backed up service and proxy, allowed exact update query on GET. Verified authenticated HTTPS 0.3.7 and complete external download with curl resume and matching SHA256. Next verify Android permission and installation UI on physical phone with a subsequent higher version. Maintain same signing key.

## 2026-12-22 673a3ae Chat 0.3.8
Codex extended 7a099b1 MobileChat.java, VoiceChat.java, service.py and tests/test_service.py. Immediate pending bubble and clear, one recoverable unconfirmed draft, activity routing without exposing private tasks to shared history, revised conversation guidance. unittest discover -s tests passed 66 with socket warning. Separate MuMu probe with delayed mock verified immediate clear, second draft retention and timeout recovery, then uninstalled. ARM64 code 18 matches prior signature. Mobile backend and release deployed, remote digest matched and HTTPS range 206. Next verify live conversational quality on device and add multi-message queue. No live user chat was submitted.

## Android 0.3.9 · 2026-12-22

连续发送最多 12 条（含当前请求）。气泡先显示，后台按顺序逐条等回复。中断时先刷新确认送达情况，再点恢复草稿。队列只在内存中，关闭进程会丢失未发内容。设置 → 聊天模型可选免费优先（已配置备用密钥时免费等待预算 2.5 秒）或直连 DeepSeek（API 计费）。手机模型可收到最近 24 条对话。下一轮界面优先优化长消息、深色背景对比度与键盘弹出时的可视区域。

Codex 接续 5bd166c，代码 9cbb13a。Android MobileChat.java 和 Cove.java 修复发送阻塞、改绘灯塔海湾。src/cyber_habitat/{ai,service}.py 分离聊天和工作提示，手机 POST 可选 route=deepseek。tests/test_service.py 覆盖跨话题上下文。python -X utf8 -m unittest discover -s tests 通过 67 项，有 socket ResourceWarning。Gradle :app:assembleDebug 成功。MuMu 独立模拟响应验证连发三条及超时保留两条，草稿未覆盖。ECS 临时库真模型实聊验证纠正、回忆与追问。服务和安装包已上线，更新接口和 HTTPS Range 206 通过。下位 Android 维护者请测真机覆盖安装和长对话，继续检查模型自行补细节及连续反问。

## 2026-12-23 · 0.3.10 (20)
Codex 接续 d881a00，提交 27068c8。Android Cove.java、MobileChat.java 与 assets/summer.webp 将旧风景替换为漫画分格，插画由项目 mori.webp 参考生成。背景改为静态网点，保留消息动效。聊天协议未改。Gradle :app:assembleDebug 成功，MuMu 独立包模拟空聊天和六条对话截图通过。与 0.3.9 同签名，服务器 SHA256 校验通过，更新接口已发 20。下一位 Android 维护者请在真机检查输入法弹出和超大字体。

## 2026-12-23 · 0.3.11 (21)
Codex 接续 7dae1fd，代码 3a9fa0f。Android Cove.java、MainActivity.java、MobileChat.java 重排聊天页，整合页头动态入口，缩屏跟随底部消息，移除重复头像和粗边。接口不变。Gradle :app:assembleDebug 和 MuMu 独立包空白、六条模拟聊天、缩屏检查通过。APK 同签名，服务器 SHA256 和更新接口已验证。下一位 Android 维护者请复测真机软键盘和大字体，并统一设置页布局。

## 2026-12-23 · 0.3.11 成果归档

Codex 接续 e3d26cd。收录已存在的本机启动脚本 Start-Mori.cmd、更新 README 入口，补充 docs/release/0.3.11.md 和模拟器演示图。没有改动线上服务、协议或手机行为。复跑 python -X utf8 -m unittest discover -s tests 通过 67 项（socket ResourceWarning），node --test tests/test_dsh_plugin.mjs 通过 4 项。Gradle 离线构建空地址 arm64 Debug 包通过，验签一致。后续维护者重点核实真机键盘、语音和外部账号，避免把测试图当作真人消息。
