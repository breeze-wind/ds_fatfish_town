# AI Handoff

> Update this file before ending every meaningful AI work unit. It is the short, current-state entry point for the next AI; keep durable product decisions in `README.md` and detailed evidence in `docs/`.

## Work capabilities first and OFM on ECS

- The user deferred group chat and prioritized chat-driven work. The README now schedules role/prompt creation and edits first, attachment work second, and scoped DSH project work third. The first acceptance workflow creates an editable role proposal, saves on approval and verifies restart and rollback.
- `scripts/run_mori_ofm.py` supports `--standalone` and `--probe`. It reads the gateway credential directly from the selected local settings and uses a fixed synthetic message with no database access. Startup, model-list and permission errors have independent messages. See `docs/dsh-ofm.md`.
- Isolated ECS test: OFM standalone 3.1.2 and Node 22.19.0 under `/opt/mori-ofm-test-312`. Transient systemd unit `mori-ofm-probe-312` runs as a dynamic low-privilege user with state in `/run/mori-ofm-probe-312`, LAN relay off and listener on IPv4 loopback at port 18900. This test setup does not auto-start after reboot. The initial `StateDirectory` attempt failed because OFM rejects symlinks in managed storage.
- Actual results: healthy OFM endpoint, authenticated model list had 24 entries, and the Mori client received the expected marker from `kilo-auto/free`. A separate JSON-mode probe returned the expected synthetic role name and a non-empty prompt. Only generated test text was sent. Existing ECS phone chat still runs its DeepSeek configuration. Leave provider selection explicit because OFM uses different upstreams. The temporary desktop forward setting change was reverted after moving the test to ECS.
- Local `python -m unittest discover -s tests -q` passed 34 tests. Standalone launcher checks verified valid settings, a disabled listener and rejection of a non-loopback plugin host. Next: implement role proposal lifecycle and accept/cancel tests. Before making OFM a persistent alternate phone route, confirm which real chat context may be sent to its upstream and configure non-symlink durable state.

## Android 0.1.5 one-tap voice

- `VoiceChat.java` starts continuous turns from the main mic button. Its label follows recognition and playback. A separate stop control ends the current voice session, including while a text reply is pending. The options menu preserves one-shot recognition and explicit opt-in for network system speech.
- `MobileChat.java` forwards foreground state and stops voice on invalid voice-originated requests. A response received after ending voice still appears in chat. No API, credential, or SQLite changes.
- Gradle `:app:assembleDebug` built `work/android-preview/Mori-0.1.5.apk` with version code 6. APK Signature Scheme v2 passed and certificate matches 0.1.4. SHA-256 `997F4CC2F2FF5B93879A9986554E97A4E1F553D4D12C6820E7F4C0A477CB9547`.
- Source commit `3ab17d6` is on `origin/main`. The APK is staged on the existing mobile ECS and passed a complete server-side HTTPS download and SHA-256 check. The chat backend was left running as deployed. The handoff deliberately omits the expiring signed download URL.
- All 34 Python regression tests passed with a socket ResourceWarning. Native audio still needs a physical-device pass, including first-time mic permission, a single spoken turn, two continuous turns, interruption, and ending before an in-flight reply. Steps are in `android/README.md`. Milestone subject: `Simplify Android voice session controls`.

## Android 0.1.4 companion home

- `MainActivity` puts the existing original Mori portrait and chat first, with notes, file tools and update controls in a collapsible panel. `PetPortrait` reacts to listening, waiting and reply playback with short position transitions. No new art assets.
- `MobileChat` restores up to 30 text messages from private device storage before syncing with the configured HTTPS server. Server history and signed attachment URLs refresh over the existing API. The cache does not save attachment URLs. No API or database migration.
- `VoiceChat` can rearm after the reply is read aloud with continuous mode enabled, the composer empty and the app foregrounded. Barge-in stops TTS before recording. Backgrounding disarms it, and failures leave the user in control of retrying.
- Gradle `:app:assembleDebug` built `work/android-preview/Mori-0.1.4.apk` at version code 5 using JDK 17, SDK 35 and build tools 35.0.0. SHA-256 `ADB2BB730381EE722855D68A5CDFF9522F795E43693627CB6E58D57C9DFBC1EC`.
- APK signature v2 verified with the same signing certificate as 0.1.3. The existing mobile ECS serves the new APK through a file-specific signed HTTPS link. The ECS copy passed the same SHA-256 check and required no backend restart. Generate a fresh signed link from the staged attachment if the test link expires.
- `python -m unittest discover -s tests -q` passed all 34 with one socket ResourceWarning after temporarily allowing the suite to reach its loopback fixtures. ADB listed no phone. The next acceptance pass is to upgrade from 0.1.3, reopen to see cached history, speak two consecutive turns, interrupt playback and verify background stops audio. See `android/README.md`. Milestone commit subject: `Build Mori companion home and continuous voice`.

## Android voice and genuine local inference

- Android `VoiceChat.java` adds tap-to-talk, live partial transcription, final-text delivery over the existing authenticated chat API, and reply TTS. It defaults to on-device recognition and a non-network Chinese voice when installed; online system voice requires the explicit checkbox. This is turn-based audio, not streaming speech synthesis or full-duplex audio. No audio is uploaded to Mori.
- `Start-Mori-Local.cmd` / `scripts/run_mori_local.py` start the existing KoboldCpp on 127.0.0.1:5107, discover the loaded GGUF model, and start Mori with `dsh-sdk-local` and offline mode. It accepts a custom GGUF or optional direct mode; the parent owns only its child model process. Our Free Model remains a separate cloud proxy.
- Existing Qwen3 8B file was incomplete. Downloaded the 491,400,032-byte official Qwen2.5 0.5B Q4_K_M artifact to ignored `work/local-models/` and verified the advertised SHA-256. Real `--probe` used DSH SDK → KoboldCpp/Qwen on CPU and returned “测试成功” while Mori was configured offline; the model process was shut down afterwards. No cloud model request in the probe.
- Built `work/android-preview/Mori-0.1.3.apk`, version code 4, verified APK Signature Scheme v2; SHA-256 `0C0573AD37A3B55D91B26E7FCE5EB54C67B4DCAE1EA76ECC1BA186846BB17F2F`. No physical-phone speech recognition, speech playback, VPN, or deployment acceptance. See `docs/voice-local-model.md`. Next: have a phone on the private HTTPS route, install the APK, and try microphone permission, Chinese dictation and reply playback while the local launcher runs.

- Delivery follow-up (2026-12-16): pushed voice/local milestone `357a55c` to `breeze-wind/ds_fatfish_town`. Confirmed `E:/Mori/Start-Mori-Local.cmd` is present and APK metadata declares version 0.1.3 (code 4) and microphone permission. Started the Windows service on loopback; `GET /ai/status` reported `dsh-sdk-local`, `route=local`, `offline_only=true`, and the loaded Qwen model. SDK ADB listed no connected device. No private HTTPS relay was configured here, so phone speech and updates remain open.

## Isolated DSH SDK chat backend

- Added `src/cyber_habitat/dsh_sdk.py` and optional `dsh-sdk` provider. It uses the official SDK stdio protocol with a fresh temporary Harness home, disables shell, terminal and filesystem/editor rows, and verifies the composed configuration before each launch. Mori's existing history, offline gate and validated attachment catalog remain authoritative. No SDK runtime is bundled into the APK.
- Launch with `Start-Mori-DSH-SDK.cmd` or `run_mori_ofm.py --sdk`. The Win32 defaults reuse the existing Node binary and built DSH checkout. The ordinary OFM gateway launcher remains available.
- Verified the actual installed DSH CLI in an isolated profile against a temporary loopback OpenAI-compatible streaming endpoint. One synthetic turn returned `Mori SDK works`; the captured model request advertised zero tools. The fixture logged a connection reset after the response; the SDK delivered the expected text and finished. No real OFM upstream, arbitrary coding workflow, phone or deployment test.
- Git fetch matched origin. Milestone: `Add isolated DSH SDK chat backend`. Opening the existing OFM loopback gateway is still required for real use; the next verification should use non-sensitive test messages and confirm ordinary and JSON/attachment responses from the chosen model.

## DSH Our Free Model adapter

- `HABITAT_AI_PROVIDER=dsh-ofm` reuses the plugin's loopback OpenAI-compatible gateway. Dedicated key and explicit model; cloud/offline and filename-catalog policy are checked separately from loopback transport. Android client and existing direct DeepSeek launch path are unchanged.
- Added `Start-Mori-DSH.cmd` and `scripts/run_mori_ofm.py`; read the existing gateway settings into process-only credentials, fetch the authenticated roster and let the user select a model. See `docs/dsh-ofm.md`.
- Verification: temporary HTTP gateway verified roster, dedicated Local Gateway Key, Android chat, named attachments with private catalog, JSON attachment selection with explicit opt-in, and zero gateway calls in offline mode. The launcher refused to start with the real disabled gateway. Fetch matched origin before edits.
- Inspected installed DSH desktop dependency: bare-name 2.1.0 package with local models and chat routes, port 18899 but gateway disabled. DSH had a live window, so no settings file changes or restart were made. Windows computer-use confirmation policy reserves generation of a persistent gateway key for an explicit action; no real provider call. Next: enable only the loopback gateway in DSH, run the launcher, then verify a synthetic chat against the selected real model. DSH SDK and tool layer are not wired by this adapter.

## Android chat with attachment delivery

- Native `MobileChat.java` connects over authenticated HTTPS and renders attachment cards inside assistant messages. Cards can stream/preview, save and open in place, share, or invoke the existing APK verifier. Manual attachment preview remains separate.
- `/mobile/chat` is opt-in, bound to one configured resident ID; `/mobile/files/` serves only signed short-lived links for staged files and accepts HEAD and byte ranges. SQLite v5 stores attachment IDs in the conversation. The regular browser contract is unchanged. Local models can see staged filenames. Cloud catalog sharing is off unless explicitly enabled.
- Built `work/android-preview/Mori-0.1.2.apk` (version code 3) after installing SDK platform/build tools 35. Gradle :app:assembleDebug succeeded and apksigner verified APK Signature Scheme v2. SHA-256: `06DB00BD3D4C67270206E37D29C4D876EFAFEB6734BF16A8AF381A8556F39214`. APK is an ignored local artifact.
- `python -m unittest discover -s tests -q`: 34 passed with a socket ResourceWarning. A temporary real HTTP server with a fake model produced four attachment cards (MP4, PDF, ZIP and APK transport fixture), verified byte-for-byte downloads, 206 range, HEAD, unsigned link rejection, auth rejection, history and old API shape. Not a device preview/playback test. ADB listed no device. No server deployed.
- DSH connectivity check could not submit: Windows PowerShell blocked the existing bridge script. No script policy change. Fetch matched origin before edits; milestone commit `Connect Android chat to Mori attachment delivery`. Setup and acceptance: `android/README.md`. Next: connect a phone to the private HTTPS service, verify preview/open/install and capture any codec or installer issues.

## Android attachment cards

- Added `Attachments.java`: on-demand HTTPS streaming or preview, download into app-private storage, persistent cards with Open/Share, and APK handoff to the existing validator/installer. Supports a local preview screen via pasted HTTPS links; no Android chat/backend send path yet. Limits, supported formats and future attachment metadata are documented in `android/README.md`.
- Updated Android manifest and FileProvider private paths; `MainActivity` reuses the existing installer for a downloaded APK. No Windows, server or signing changes.
- Git fetch matched origin before changes. Commit: `Add Android attachment preview and download cards`. Staged whitespace and credential pattern reviewed. Gradle 8.11.1 reached dependency resolution for compileDebugJavaWithJavac but failed because no Android SDK path was available; no compiled APK or phone test. Next: finish SDK setup, build the APK, verify MP4/PDF/ZIP/APK on a phone, and feed this card renderer from authenticated chat messages.

## Android APK update prototype

- Added native Android application `io.github.breezewind.mori` under `android/`. It packages the original illustration only, responds to taps and stores one note with private SharedPreferences. A user-selected APK is staged in cache, checked for matching identity and certificate plus greater versionCode, and handed to the Android system installer on request. No network permission, no in-phone AI code execution or signing key.
- `scripts/build_mori_android_preview.ps1` builds version 1 and 2 with the same development signer. Version 2 enables a foreground ten-second native vibration timer; upgrade acceptance requires both the timer and v1 note on a physical device.
- Fetch showed zero divergence. Milestone: `Add Android shell and signed APK update flow`. See `android/README.md` for build requirements and instructions. No server deployment or physical device acceptance. Next: build the pair with the SDK, check installation, then wire the chat-to-DSH build job and private artifact delivery.

## Local offline experience

- Added a process-wide offline switch to `service.py` and `ai.py`. Start in this mode by setting the process environment variable `HABITAT_OFFLINE=1`, or toggle it in Settings → Model connection. Remote completions and OneBot are blocked while enabled; enabling pauses scheduled autonomy. An existing loopback model remains available and its requests bypass proxy settings. A DeepSeek key saved from the browser is loaded only for the official DeepSeek route.
- `habitat.html` reports local/cloud configuration, keeps separate drafts per resident in browser local storage, and never auto-sends them. Existing localhost endpoints serve the world, animation, history and saved notes. No bundled local model and no native app was built. Use the existing Windows launcher and open the local page.
- Fetch succeeded; local main had only the unpublished fish-house preview commit ahead of origin. No runtime/phone test or deployment was performed. Commit: `Add Mori offline mode and local chat drafts`. Next: cold-start on a disconnected machine, then repeat with a preinstalled local model; choose a stable Android application ID and signing key before distributing any private APK.

## fish-house default theme preview — 2026-12-02

- Upstream: `jiuchai/fish-house@a3245661ea5bc659fb8656f4ddd21002eed6c26e`, `assets/default_theme.zip`. The manifest supplies seven MP4s. Extracted verbatim into ignored `work/fish-house-preview/` with `python -X utf8 scripts/import_fish_house_preview.py work/fish-house-preview/upstream/assets/default_theme.zip`. The importer checks types, bounds and MP4 signature and writes to fixed destinations. No direct asset license was identified in theme metadata.
- Open generated `work/fish-house-preview/index.html` in Edge/Chrome. Tracked template `previews/fish-house.html` provides full-screen viewing and phone/computer action sequences with rest looping. No changes to the main app or deployment. Next: browser playback review before integrating the visual direction into Mori.
- Fetch succeeded; main matched origin before work. Import reported seven files and `git check-ignore` confirmed generated output is ignored. Browser playback was not run. Milestone: `Add local fish-house video preview`.

## Mori transition playback — 2026-11-20

- `src/cyber_habitat/habitat.html` now uses two inline video elements and a 180 ms crossfade. The active clip remains visible while the incoming clip loads and starts presenting frames, so action switches no longer deliberately show the larger fallback illustration. Stale play callbacks are ignored. Greeting returns to the resident's current idle/sleepy state.
- The same four local clips are used. Source animation scale jumps, dropped frames within a clip, and a larger motion library remain separate work. No API, database, or deployment change. Reload the existing local page; HTML is read from disk on each request.
- Local and remote main matched after fetch. Commit: `Crossfade Mori action clips without flashing the fallback`. Staged whitespace and added secret-pattern checks only; this change has not been exercised in a browser. Next: confirm switch appearance and inspect original per-frame clip sizes if any jump remains.

## Private two-person room

- Implemented a standalone loopback HTTP room in `src/cyber_habitat/duo.py` and `duo.html`, on port 8766. Two distinct bearer invitations survive restarts, and text persists in ignored `data/duo.sqlite3`. The existing Mori chat, API credentials and world data are separate. No AI or animation changes.
- Start with `Start-Duo.cmd`; installed a local shortcut wrapper at `E:\Mori\Start-Duo.cmd`. For private HTTPS access and the JSON protocol, see `docs/two-person-room.md`.
- Fetched `origin/main` before changes; no divergence. Milestone: `Add a private two-person chat room`. Checked the staged diff and credential patterns; no runtime test was run. Tailscale was not found in PATH or its standard Windows install path; no network configuration or server deployment was performed. Next: provision a private connection, then verify two client devices can exchange text and reconnect with their original identities.

## Community 大肥鱼 animation preview — 2026-11-19

- Added optional source-checkout preview files served by `src/cyber_habitat/service.py` and selected by `src/cyber_habitat/habitat.html`. `python -X utf8 scripts/fetch_whale_preview.py` pins and fetches four transparent VP9 WebMs into a Git-ignored directory. Idle, greeting (女仆屈膝礼仪), thinking and low energy use separate clips; chat focus and the existing interaction logic are retained. The browser setting persists locally, and a missing or unsupported clip or the reduced motion setting falls back to the original Mori illustration.
- `README.md` and `THIRD_PARTY_NOTICES.md` explain how to get the preview and its CC BY-NC-SA 4.0 asset terms. Credits are shown alongside the animation. The original illustration remains the packaged asset; downloaded video bytes remain local.
- Validation: four clips downloaded and `ffprobe` identified VP9 and alpha for all four. The local service on 127.0.0.1:8765 returned 200 for health, home and all four media URLs, and 404 for an unknown clip. Edge played all four videos; the greeting click focused chat, and the preview switch restored the illustration and persisted on reload. Browser check used synthetic API responses; no model request or remote deployment. `git diff --check` passed.
- Git fetch succeeded after retry outside the sandbox. Pre-change `main` was 13 commits ahead and zero behind `origin/main`; nothing to merge. Milestone commit `217c0bf` was pushed to `breeze-wind/ds_fatfish_town` on `main` after verifying the GitHub login and checking the outgoing patch history for credential patterns. Preserve the unrelated, untracked `Start-Mori.cmd`. Next: decide whether to keep this look as reference, then create separately licensed Mori motion assets for the Android release.

## Whale-girl Mori browser redesign

- Replaced the old whale SVG with original generated whale-girl art. The transparent `src/cyber_habitat/mori.webp` is packaged with the app and served at `/mori.webp`.
- Rebuilt the home page around the illustration and chat. Chat bubble structure follows daisyUI under MIT, with attribution in `THIRD_PARTY_NOTICES.md`. The artwork and styles are local. Resident status is collapsible, and the existing model, memory, and world controls are below the chat.
- Git fetch was attempted but failed during GitHub DNS resolution. The last known `origin/main` has no remote-only commits. The unrelated local `Start-Mori.cmd` was preserved.
- Rendered the actual HTML and local WebP in Edge at 1200×830 and 390×844 with synthetic API responses. Both layouts loaded the image and conversation, had no horizontal overflow, and focused the chat input on character click. Screenshots are `mori-desktop-preview.png` and `mori-mobile-preview.png` in the parent task workspace. No live model call was made.
- A separate real HTTP check with an in-memory database returned 200 for both the homepage and the WebP route.
- Local delivery is the commit titled `Redesign Mori as a whale-girl companion`. Restart the Python service to register the new static route, then reload the page. No remote deployment.

## Editable user-controlled memories — 2026-11-18

- Code commit: `e7f844c` (`Allow editing user-saved memories`). After `git fetch origin`, `main` was 11 commits ahead of `origin/main` with no remote-only commits. Push was attempted and failed because Git Credential Manager could not start and Git had no username while terminal prompts were disabled. A follow-up documentation commit records the exact code-commit pointer and change-ledger entry; local `main` is now 12 commits ahead.
- Added `PUT /residents/{id}/memories/{memory_id}` and an inline editor in the “她记住的事” panel. Notes remain user-authored, limited to 240 characters and 20 per resident. Duplicate text returns `409`; missing notes return `404`; no-op edits do not create events. Real edits append `resident.memory_updated` with only the memory ID, preserving note privacy in the event log.
- Updated the service contract, main README feature summary, memory disclosure and event label. Automatic extraction/correction is still not implemented; the user explicitly edits the note.
- Validation boundary: no automated tests were added or run for this slice. `git diff --check` passed. Restarted the loopback service; `GET /healthz` returned `ok`. CRUD behavior for the new editor remains unverified. The existing in-app browser cannot reach the host-local listener; do not expose unauthenticated port 8765 to LAN or internet.
- Previous saved-memory milestone and real-model check remain immediately below. The real-model test used synthetic data only. Android native shell, secure phone connection, APK/device validation and GitHub write access remain open.

## Saved-memory model check and local preview — 2026-11-18

- Real-model check: passed one direct DeepSeek prompt check using only a synthetic saved note (“call the test user 小明”); the model replied “记得，你让我称呼你小明。” This confirms saved-note prompt inclusion for one request. It is not a browser end-to-end test or a reliability study; no private user data was sent. Details and limits are in `docs/mori-dialogue-design.md`.
- Temporary evaluation artifact: `.ui_memory_eval.py` was only a disposable UI harness and has been removed. The earlier fake-model UI smoke test and 34-test result remain the latest full-suite evidence; no tests were rerun for this documentation update.
- Preview: restarted the service on loopback and verified `GET http://127.0.0.1:8765/healthz` returned `ok`. The Codex in-app browser still reports `ERR_CONNECTION_REFUSED`, so its access to the host-local service is not verified. Do not expose the unauthenticated service to LAN or internet to work around that isolation.
- Git: `885964f` (`Document real model memory check`) records this documentation update. `git fetch origin` succeeded; remote had no new commits and local `main` is 10 commits ahead. `git push origin main` was retried and failed because Git Credential Manager could not start and Git had no username while terminal prompts were disabled. Keep all local commits; do not reset. GitHub still lacks these local changes.
- Next: show the user the refreshed page, collect concrete examples of unnatural dialogue, then improve Mori's persona and editable/correctable memory. Native Android shell, secure phone connection, and APK/device validation remain outstanding.

## User-controlled Mori memory — 2026-11-17

- Code milestone: `e6fabb4` (`Add user controlled resident memories`). SQLite schema v4 adds up to 20 user-saved notes per resident (240 characters each). The local API lists, adds, and deletes them; each change appends a world event containing only the memory ID, not the note. Chat prompts include saved notes as user data, and deleted notes disappear from future prompts. The browser has “她记住的事” with a clear disclosure that saved notes go to the configured model on later chats and that deleting a note does not erase original chat history. `docs/service-api.md` and `docs/mori-dialogue-design.md` describe contracts and limits.
- Verification: `python -m unittest discover -s tests -q` passed **34 tests**, including add/duplicate/cap/resident separation, prompt inclusion/removal, deletion, and restart persistence. A ResourceWarning about an unclosed socket appeared once during the suite; all tests passed and its origin was not isolated. Browser UI smoke test on a temporary fake-model server saved a synthetic note and displayed it after reload. Deletion was verified through the API test, not a browser click. `git diff --check` passed and the changed files had no high-confidence credential pattern.
- Local data migration: before opening the existing local world with new code, a consistent SQLite backup was made at `data/world.sqlite3-pre-v4-20261117.bak` (Git ignored). The restarted loopback service returned `health=ok`; the database migrated from schema 3 to 4 and still held one resident and 10 chat messages. The new memory route returned an empty list for the existing resident. The API key was not printed or committed. Temporary fake-model test processes were stopped; no Linux server or production environment changed.
- Product limits: this is manual, user-approved memory only. Mori does not automatically extract, edit, reconcile, or expire facts; recent chat still stops at 12 messages. Real-model behavior with a saved memory has not been tested. An Android APK/overlay and secure phone connection remain outstanding; the local browser page is available at `http://127.0.0.1:8765/` while the local service runs.
- Git: `origin` remains `https://github.com/breeze-wind/ds_fatfish_town.git`. `git push origin main` was attempted after this handoff and failed again because this session has no GitHub credential (`could not read Username`; prompts disabled). The connected GitHub app identity is `bding5746-del`; repository metadata reports `pull=true`, `push=false` for that identity, so the connector cannot upload this work either. Local `main` is now nine commits ahead of `origin/main`; `e6fabb4` and this handoff are **not on GitHub**. Connect a write-capable `breeze-wind` credential and push; do not reset away local commits.
- Next concrete step: have the user try the page and provide exact examples of speech that feels artificial, then tune the character profile and add memory editing/correction. Implement a repeatable conversation quality harness without auto-promoting model guesses into facts. Prepare native Android build tooling and authenticated phone access before promising an APK.

## Grounded Mori dialogue after real-model review — 2026-11-17

- Code milestone: `c606b36` (`Ground Mori dialogue in verified resident actions`), built on browser prototype `e25884a`. `store.recent_actions()` reads only this resident's approved action events; `respond_to_resident()` supplies them to `conversation_prompt()`. No HTTP endpoint or database schema changed. Old assistant messages remain dialogue context, never evidence that a physical action occurred.
- Real-model evaluation: on temporary empty residents, nine `deepseek-flash` calls were sent through the local page using only synthetic test phrases. Initial sample invented locations and objects; intermediate prompts still repeated “发呆” and asked why the user was asking. The final three-turn sample answered “干嘛呢？” twice and “你不是有创作吗？” once: it distinguished current thought from completed work, did not claim unrecorded physical actions, and did not end the repeated question with another question. This is one sampled sequence, not a controlled quality study; some language remained overly literary. No private conversation data or API key was printed. Exact token/cost data was not collected. Details: `docs/mori-dialogue-design.md`.
- Validation: `python -m unittest discover -s tests -q` passed **32 tests** after final code edits; `git diff --check` passed; high-confidence secret scan of changed files found none. The local main service was restarted on `127.0.0.1:8765` and returned `health=ok`. Temporary evaluation processes on ports 8767–8770 were stopped and their temporary databases deleted. No Linux server or online environment changed.
- Limits: backend still uses only the most recent 12 chat messages and at most five verified actions; there is no durable personal memory, autonomous thought stream, Android APK, overlay, or authenticated phone connection. UI and prompt are usable local prototypes. The user should judge whether Mori's present tone is too poetic or still robotic before a style is locked in.
- Git: this work started from local `main` five commits ahead of `origin/main`. `git push origin main` was attempted after this handoff commit and failed again: terminal prompts were disabled and Git could not read a GitHub username. Local `main` is now seven commits ahead of `origin/main`; `c606b36` and this handoff are not on GitHub. Reconnect a write-capable `breeze-wind` Git credential, then push without resetting local commits.
- Next concrete step: show the refreshed local page to the user for a few real conversations; gather exact examples of unwanted responses. Then implement an editable character profile and user-controlled memory with correction/deletion, plus a repeatable multi-seed conversation evaluation. Android native shell and secure phone access remain the larger product gate.

## Mori mobile browser prototype and dialogue tuning — 2026-11-17

- Code milestone: `e25884a` (`Build Mori chat-first browser prototype and tune dialogue`). `src/cyber_habitat/habitat.html` now shows the resident as an original inline SVG whale, stored conversation and real state. Tap focuses the input; the UI links greeting, listening, thinking, speaking and low-energy motion to actual interactions or recorded values. Previous world intention is labeled as previous rather than presented as live activity. Model/world/optional autonomy controls remain in expandable settings.
- `src/cyber_habitat/ai.py` separates general persona from chat instructions. Chat now responds to the specific topic, uses recent history to avoid repeated filler, limits gratuitous questions and forbids claims of unrecorded activity. DeepSeek non-thinking conversation temperature is 1.3 per its published general-conversation recommendation; structured JSON action temperature is 0.7. See `docs/mori-dialogue-design.md` for evidence and the planned real-model review.
- Browser proof: checked the page at 390×844 and desktop width. On a separate server with a temporary SQLite database and a fake local model, submitted one message through the page; the reply and both messages remained visible after reload. Tapping the whale focused the input and set the greeting state. This does not validate the quality of a real DeepSeek answer.
- Tests: `python -m unittest discover -s tests -q` passed **29 tests** after the prompt/parameter changes; `python -m unittest tests.test_ai -q` passed **6 tests** after the last test-fixture cleanup. `git diff --check` passed; high-confidence secret pattern scan of changed files found none. The local service at `127.0.0.1:8765` was restarted and returned `health=ok`, `residents=1` after commit. No server deployment or production change was made.
- Build limits: no Android SDK, Gradle, or connected ADB device was found on this Windows machine. This is a working mobile-sized **browser preview**, not an APK or Android overlay. The local service is unauthenticated and must stay on loopback; phone access needs authenticated HTTPS before exposure. No live DeepSeek comparison or user acceptance test of the new dialogue has been run; the configured key was not printed or committed.
- Git: `git fetch --all --prune` succeeded at task start; `origin` is `breeze-wind/ds_fatfish_town`. The branch was three commits ahead of `origin/main` before this work. `git push origin main` was attempted with interaction disabled and failed because Git has no GitHub username/credential in this session (`could not read Username`). Local `main` is five commits ahead of `origin/main`; the code and this handoff are **not yet on GitHub**. Do not discard local commits to match remote. The account holder needs to connect Git credentials for `breeze-wind` or give this workspace a write-capable GitHub connection.
- Next concrete work: run a small, cost-aware A/B review of the exact user examples in `docs/mori-dialogue-design.md` using a disposable database; adjust persona/history handling based on observed answers. Then build the native Android shell with licensed/original assets, authenticated phone connection, and device validation. Keep QQ and autonomous world behavior optional.

## Coopanion reference audit — 2026-11-17

- User provided official site `coo.palailab.org` and a Bilibili tutorial. Official source is `Pal-AI-Lab/Coopanion`; current app is a Windows/macOS/Linux Electron desktop pet assembled from Cortico, Cormini, and a desktop pet World. See the new section in `docs/reuse-audit.md` and the link in `docs/android-pet-plan.md`.
- Source inspection found a figure pack, canvas/mesh rig, springs, transparent desktop host, bubbles, and touch/drag events. Current code is AGPL-3.0-or-later; whale textures are excluded from that grant. The project README says releases through 0.1.10 were MIT, which does not license the current code as MIT. No binary was downloaded or unpacked; `electron-builder.yml` has `asar: false`, and the source is already public.
- The Bilibili page was not readable through the available web reader, so the tutorial's contents were not verified. No Cyber Habitat behavior, server, account, or test state was changed in this audit. The next implementation step remains an Android pet shell with independently sourced art and state-linked interaction; any direct source import needs file-level license review.
- `git fetch --all --prune` succeeded before these edits. Local `main` was two commits ahead of `origin/main`; the current connected GitHub identity remains read-only for the target repo.
- Documentation-only audit was committed at the current `HEAD`. `git diff --check` passed and no high-confidence credential pattern was found in the changed files; tests were not run. The push attempt returned `could not read Username` with interaction disabled, so local `main` is now three commits ahead of `origin/main` and this audit is not yet on GitHub.

## Product priority update — 2026-11-17

- User clarified that routine autonomous activity can wait. Prioritize a vivid, human-like Android desk pet and chatbot with polished UI. Use `docs/android-pet-plan.md` as the current plan; older autonomy-first/PWA-first/QQ-first statements below are historical.
- Identified the TapTap reference `小鲸鱼：会记住你的桌宠` and matching public repository `yuan10-06/xiaojingyu`. The repo has MIT code, Android source, and a GitHub release APK. Its own asset notices do not grant blanket redistribution rights for animations/Live2D/fonts. Source and exact audit links are recorded in the current plan.
- This work unit changes documentation only: README, product-direction history, new Android plan, and this handoff. No application code, tests, server, or account settings were changed. `git fetch --all --prune` succeeded; `main` was one local commit ahead of `origin/main` before these edits.
- Next implementation step: file-level audit of reference Android overlay/animation code, then a native Android shell with Mori's main view, chat, and a small state-linked animation set. Keep existing server loopback-only until authenticated HTTPS access is implemented.
- GitHub publishing still needs a credential/account with write access to `breeze-wind/ds_fatfish_town`; the last connected GitHub app account had only pull permission.
- Local commit for this plan: current `HEAD` on `main`. `git diff --check` passed and the changed documentation matched no high-confidence credential pattern. No tests were run because behavior/code did not change. `git push origin main` was attempted and returned `could not read Username` with interaction disabled; local `main` is two commits ahead of `origin/main`.

## Direction update — 2026-11-17

- The user reviewed the prototype and approved a dedicated Cyber Habitat app as the primary phone experience. QQ is now an optional later adapter. Read `docs/product-direction-2026-11-17.md` before planning new work; it supersedes the October QQ-first priority below.
- The user found promising desktop-pet animation material, but has not supplied files or licensing details. Build an animation-state contract and mobile view with placeholders first; inspect the real material before importing it.
- Current source review found only the existing static `habitat.html` UI, server API, SQLite core, and prepared but unverified QQ bridge. No new app code or runtime test was performed in this documentation update.
- Repo sync: `git fetch --all --prune` succeeded on 2026-11-17; local `main` was clean and matched `origin/main` at `b98b648` before editing.
- The direction update was committed locally at the current `HEAD`. Push was attempted, but Git's stored GitHub credential is currently unavailable (`could not read Username` with noninteractive prompt disabled). The connected GitHub app is authenticated as `bding5746-del` and reports read-only access to `breeze-wind/ds_fatfish_town` (`push=false`). Local `main` is one commit ahead of `origin/main`; do not claim this update is on GitHub until the correct account or write access is restored and the remote head is verified.
- Next action: implement the first mobile home view and animation-state binding, then work through authenticated HTTPS phone access and actual device acceptance. Improve Mori's behavior alongside the UI. Ask the user for the desktop-pet asset/link and whether they mean in-app animation or system-level pet overlay.

## Snapshot — 2026-10-26

### User goal and fixed decisions

- Build Cyber Habitat around an AI resident who mostly chooses what to do himself. Complete Mori before broadening the world.
- DeepSeek direct API is approved for explicit send/AI-advance calls; context and API cost must remain bounded. Timed autonomy is opt-in and off after restart.
- Phone-synchronized interaction is a priority. Use private QQ messages through NapCat + OneBot v11 with a dedicated bot QQ account, separate from the user's phone sender.
- DSH is the user's desktop GUI and existing compiled/source project. Reuse it as an optional plugin/tool surface; do not invent a DSH runtime API or make Cyber Habitat depend on it.
- Develop locally on Windows/WSL2 with Git. The server is Linux. Use Docker Compose only for isolated testing until production deployment is separately authorized.
- The user asked for durable multi-AI collaboration: sync the newest GitHub state, attempt merges, record code overrides, and leave a handoff every time.

### Current local repository

- Project directory: `work/cyber-habitat`.
- Branch: `main`, tracking `origin/main`.
- Documentation/handoff commit: `649ecfe` (`Document product vision and multi-agent handoff`). Earlier milestones: `28cb079` (NapCat service startup record), `c8ccb97` (OneBot identity/configuration record), `2af592c` (QQ resident ID guidance), `561d7ae` (test ECS DeepSeek defaults/acceptance), `67410be` (QQ bridge deployment profile).
- `.env` is Git-ignored and untracked. Re-run a secret scan (`git grep -E 'sk-|LTAI|AKIA|gh[pousr]_'` and `git log -p --all`) before publishing any later diff; the scan on 2026-10-26 found no credential strings in the tracked tree or history.
- The requested target is `https://github.com/breeze-wind/ds_fatfish_town.git` (`breeze-wind/ds_fatfish_town`). Local `origin` points here. **Push now works:** on 2026-10-26 the entire `main` history (21 commits, HEAD `aa52d99`) was pushed, `main` was set to track `origin/main`, `git ls-remote origin` returned exactly the local `HEAD` SHA for both `HEAD` and `refs/heads/main`, and `GET https://api.github.com/repos/breeze-wind/ds_fatfish_town` reports `private: false`, `default_branch: main`, `pushed_at: 2026-10-26T12:27:06Z`. The older "connected account has no write permission" blocker is resolved and obsolete.
- Network note for this Windows host: plain `git fetch`/`git push` to `github.com` failed with `Failed to connect to github.com port 443 after ~21s: Could not connect to server` while `curl https://github.com/` and `https://api.github.com/` succeeded. The connection establishes over TLS and then stalls on the negotiated HTTP/2 stream; the repo-local, untracked setting `git config http.version HTTP/1.1` makes fetch and push succeed. Re-apply it after a fresh clone. Even with that setting, individual `git fetch`/`push`/`ls-remote` calls intermittently fail with `Recv failure: Connection was reset`; retrying the same command 2-3 times has always succeeded within seconds, so retry before reporting a network blocker. Never ask for or store a password/token in chat or tracked files.
- Continue pushing to that repository only, and verify `git ls-remote origin` against local `HEAD` after each push (retry the `ls-remote` if it resets).

### Verified server state

- Isolated Alibaba Cloud Linux 3 test path: `/opt/cyber-habitat-test-20261025`.
- `cyber-habitat` Compose service has been healthy on `127.0.0.1:8765`; real DeepSeek dialogue and an AI action turn were previously verified.
- OneBot integration status returns `configured=true` and Mori's full resident ID. The phone sender and tokens are only in private server configuration; do not copy them into this file.
- NapCat image was pulled via mirror and its Compose container is running. Its WebUI responds on server loopback `127.0.0.1:6099`. OneBot HTTP port `5700` is not host-published.
- NapCat HTTP Server/Client are not yet configured in the UI. Bot QQ QR login and a real phone-to-bot message round trip are not verified.
- Alibaba Cloud Session Manager is disabled for this ECS. The account holder must enable it in the ECS console before a local secure port forward can reach `6099`. Do not open the WebUI or OneBot port to the public internet to bypass this.
- Database backup/restore and production security hardening remain unverified. This is a test deployment, not production.

### Current development priorities

1. ~~Push the local `main` branch to `breeze-wind/ds_fatfish_town`~~ — done 2026-10-26 (21 commits, remote `main` matches local `HEAD`). Keep committing and pushing each finished slice.
2. Resume the QQ loop after the account holder enables Session Manager: establish local tunnel, configure NapCat HTTP Server/Client with distinct tokens, scan QR with the separate bot account, then run and record a real private-message round trip.
3. Improve Mori's self-directed life: memory continuity, meaningful action effects, goal progress, action cooldowns, less repetitive dialogue, and controlled world-event cadence.
4. Run database backup/restore acceptance on the isolated ECS.
5. Only then consider additional residents or production-readiness work.

### Local verification boundary

- Verified on 2026-10-26 in this working tree: `python -m unittest discover -s tests -v` ran **28 tests, OK** (5 `test_ai`, 1 `test_autonomy`, 3 `test_onebot`, 12 `test_service`, 7 `test_world_loop`), and `node tests/test_dsh_plugin.mjs` reported **4 pass, 0 fail**. `pytest` is not installed on this machine, so the standard-library runner is the supported path; `tests/__init__.py` was added so plain `unittest discover -s tests` works as the README documents.
- Local HTTP smoke test on 2026-10-26 (temporary DB, loopback only): `GET /healthz` → `{"status":"ok"}`; `POST /residents` created `mori-smoke`; `POST /residents/mori-smoke/actions` with `learn` was allowed (`energy 70→60`, `growth 20→32`, `action.applied`); `attack` was denied with `harmful actions are disabled` and recorded `action.blocked`; `GET /events` returned the 3 events. The service process was stopped afterwards and the temporary DB lives outside the repo.
- Use `git diff --check` before a commit, then inspect `git status`, secrets, and the diff. Do not claim tests were rerun unless they actually were.
- Push evidence for this handoff: commit `aa52d99` (`Record GitHub push permission blocker`) plus the follow-up documentation commit at the tip of `main`; both are on `origin/main` and `git ls-remote origin` matches local `HEAD`.

## Per-task update template

Append a new dated snapshot or replace the current snapshot after preserving essential prior blockers:

- Goal and status:
- Changes/files and commit:
- Tests/commands and actual results:
- Remote state/deploy evidence:
- Open blockers or user action:
- Next concrete step:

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
