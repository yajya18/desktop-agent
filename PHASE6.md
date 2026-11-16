# PHASE 6 SPEC: Turn the agent into an installable Windows desktop app

This extends the existing project described in `SPEC.md` (Java 17+, Maven, package root `com.agent`). Phases 0 to 5 are done: capture, grid, Gemini client, executor, safety guard, agent loop, approval overlay, tests, README.

Goal: a person with a fresh Windows 10/11 laptop (no Java, no Maven, no environment variables) downloads the app, starts it, pastes their own Gemini API key once, and can run tasks from a small window.

## Work rules for you (the coding agent)

- Work in the sub-phases 6a, 6b, 6c below, in order. Use Plan mode. **After each sub-phase, STOP.** Summarize what you built, list the exact commands I should run, and say what I should see. Wait for me to say "continue".
- **Never run the agent in live mode, and never run any GUI that moves the mouse or types.** Allowed: `mvn` commands, `--help`, `--mock-llm` runs that use only the safe sample files, and unit tests. I run all live tests myself.
- Tell me explicitly what you verified by running it versus what you only verified by reading code.
- No secrets in code, logs, test files, or screenshots. The API key must never be written to any log, exception message, debug frame, or file in readable form.
- Only one new dependency is allowed: `net.java.dev.jna:jna` and `net.java.dev.jna:jna-platform` (latest stable). Use Swing for the UI (no JavaFX, no web view, no Electron).
- Keep CLI mode working exactly as before (all existing flags and tests must still pass).

## 0. Carry-over items to fix first (before 6a)

Answer YES/NO with file and line evidence for each, and fix any NO:
1. `BYPASS_FAILSAFE` (or any switch that disables the corner failsafe) does not exist.
2. `--dry-run` stops after iteration 1 with result `DRY_RUN_COMPLETE` and never sends `[DRY-RUN]` text back to the model.
3. `GEMINI_API_KEY` is only validated when a Gemini call is about to happen.
4. Default model is `gemini-3.5-flash`; a model ID with spaces gives a clear error; `--fallback-models` exists.
5. Before executing an approved action, the program waits until Ctrl, Alt and Shift are all physically released (up to 3 s), plus 150 ms.

---

## 6a. Foundation: key storage, settings, mock mode, usage tracking, focus check

### 6a.1 Refactor for a UI
- Introduce `AgentListener` (interface in `com.agent.core`) with callbacks: `onTaskStarted`, `onIteration(int n)`, `onReason(String)`, `onAction(String description)`, `onApprovalRequested(String description)`, `onWarning(String)`, `onFinished(AgentResult)`.
- `AgentController` reports through listeners instead of printing directly. A `ConsoleListener` reproduces the current console output exactly, so CLI behavior does not change.
- `AgentController.runTask(...)` must be runnable on a background thread and stoppable from another thread (use the `SafetyGuard` stop flag). Only one task may run at a time.

### 6a.2 Secure key storage (`com.agent.config.KeyStore`)
- Location: `%APPDATA%\DesktopAgent\`. Create the folder if missing.
- Encrypt the key with Windows DPAPI (`Crypt32Util.cryptProtectData` from `jna-platform`), store the encrypted bytes as `key.bin`. Never store the key in plain text.
- API: `save(String)`, `load()` returning `Optional<String>`, `delete()`.
- If DPAPI fails, do NOT silently fall back to plain text. Return a clear error and offer "use for this session only" (memory only).
- Key resolution order: session key, then `key.bin`, then `GEMINI_API_KEY` env var. The CLI keeps working with the env var.
- Key validation: `GET https://generativelanguage.googleapis.com/v1beta/models` with the key in the `x-goog-api-key` header (counts little or nothing against generate quotas). Map results to messages: 200 = valid, 400/401/403 = "key rejected", network error = "can't reach Google", 429 = "valid but rate limited".
- `toString()` of any class holding the key must mask it. Add a test that proves the key never appears in `toString()`, logs, or exception messages.

### 6a.3 Settings (`com.agent.config.Settings`)
- JSON file `%APPDATA%\DesktopAgent\settings.json` (Jackson): model, fallback models, grid, max iterations, timeout, min call interval, confirm-risky-actions (default true), confirm-all (default false), save debug frames (default false for the GUI), thinking level.
- Defaults must match the CLI defaults. CLI flags override settings. Validate every value on load; bad values fall back to defaults with a warning.

### 6a.4 Mock LLM mode
- `--mock-llm <file.json>`: the Gemini client is replaced by one that returns canned `ActionRequest` responses from a JSON file (one response per iteration, in order; after the last one, return DONE). No network, no key needed.
- Create `samples/mock-notepad.json` (LAUNCH_APP notepad, WAIT, TYPE_TEXT "hello@example.com", then DONE) and `samples/mock-click.json` (one CLICK_MARK, then DONE).
- Unit tests for the parser and the iteration flow. Do NOT run these samples live yourself.

### 6a.5 Usage tracker (`com.agent.llm.UsageTracker`)
- Count successful and attempted Gemini calls per model per day. Day boundary: midnight in `America/Los_Angeles` (Google's daily quota reset, to the best of my knowledge, so make the zone a constant I can change).
- Persist in `%APPDATA%\DesktopAgent\usage.json`.
- Expose `callsToday(model)` and a configurable per-model soft limit (default 20, editable in settings). Warn at 75% of the limit.
- Friendly error mapping in one place (`UserMessages`): 429 with daily quota -> "Your free quota for <model> is used up for today. Pick another model in Settings or try again tomorrow."; 429 with per-minute wording -> "Too many requests. Waiting a moment."; 503/overloaded -> "Google's servers are busy. Retrying..."; 400/403 -> "Your API key or model isn't accepted. Check Settings."; timeout/network -> "Can't reach Google. Check your internet connection."
- On a daily-quota 429, mark that model exhausted and switch to the next fallback model automatically if one is configured.

### 6a.6 Focus check before keyboard actions
- Using JNA `User32` (`GetForegroundWindow`, `GetWindowThreadProcessId`, `GetClassName`): before every `TYPE_TEXT`, `PRESS_KEY` and `HOTKEY`, check the foreground window. Abort the action (not the whole app) with a clear warning if the foreground window belongs to this app's own process, or is a console window (class names such as `ConsoleWindowClass` or `CASCADIA_HOSTING_WINDOW_CLASS`).
- Report as `FOCUS_LOST`. The agent re-observes and tries again, at most 2 times per task, then ends with ERROR.
- Add a unit test with an injected fake foreground provider (no real window calls in tests).

**Stop after 6a.** I will test: `mvn clean package`, tests pass, `--mock-llm` dry-run, key save/load/delete via a small CLI helper (`--set-key`, `--clear-key`, `--check-key`, which read the key without echoing it), and I will check that `key.bin` is not readable text.

---

## 6b. The window (Swing UI)

Entry point: when the app starts with no CLI arguments, open the GUI. Any CLI arguments run the existing CLI mode.

### 6b.1 First-run flow
- If no key is found: show a setup dialog with: a short explanation, a link button to https://aistudio.google.com/apikey, a masked key field (`JPasswordField`), a "Check key" button that shows the result from 6a.2, and a "Save" button (enabled only after the check passes or the user chooses "use for this session only").
- On the same screen, show this notice and require a checkbox before continuing: "Screenshots of your screen are sent to Google to decide what to do. On Google's free tier, Google may use them to improve its products. Close private windows before running tasks. Do not use this app for logins, payments or deleting important files."
- Show the panic hotkey (Ctrl+Alt+Shift+Q) and approve/deny hotkeys on this screen.

### 6b.2 Main window
- Task text field, **Start** and **Stop** buttons, a status label, a scrollable log area (read-only), a small "Calls today: N/limit for <model>" label, and a Settings button.
- Menu: Settings, Change API key, Clear API key, View logs folder, About (version, licenses), Quit.
- Settings dialog: model (editable combo; a "Refresh list" button calls `--list-models` logic and shows only models that support `generateContent`), fallback models, grid, max iterations, timeout, confirm risky actions, confirm all, save debug frames, thinking level. Validate inputs inline.
- **Start** flow: validate key and task, run a countdown dialog (default 3 seconds, configurable) that tells the user the window will minimize, then minimize the main window (`setExtendedState(ICONIFIED)`) and start the agent on a background thread. The main window and countdown dialog must be gone before the first screenshot (wait ~400 ms after minimizing).
- While a task runs, show a system tray icon with a menu: **Stop**, **Show window**. Stop uses the same stop flag as the panic hotkey. Panic hotkey must always work.
- When a task finishes, restore the window, show the result (DONE / FAILED / ABORTED / STUCK / MAX_ITERATIONS / ERROR with the friendly message) and the log.
- Approval overlay (existing focus-free overlay) is used for risky actions and `confirm-all`. It must never appear in a screenshot (dispose before the next capture).
- The GUI must never take keyboard focus while a task is running.

### 6b.3 Robustness
- All UI updates on the Swing event thread. All agent work on a background thread. Uncaught exceptions are shown as a friendly dialog with a "Copy details" button (details must not contain the key).
- Single-instance protection (a lock file or local socket) so two copies can't control the mouse at once.
- Log file `%APPDATA%\DesktopAgent\logs\` with rotation (keep the last 10 files). No key, no screenshots in logs.

**Stop after 6b.** I will test the first-run flow, wrong key, empty key, key check with no internet, Start/Stop, the tray icon, the panic key, and that the window never appears in a debug frame.

---

## 6c. Packaging and documentation

- Maven profile or script `package-windows.ps1` that: builds the shaded jar, copies only the jar to a clean input folder, and runs `jpackage` (JDK 21 is installed) to produce:
  1. `dist/DesktopAgent/` app image (zip-able, with its own Java runtime, no console window for the GUI app), and
  2. an installer (`--type exe` or `msi`) **only if** WiX is detected; otherwise print how to install WiX and skip it.
- Use `--win-menu --win-shortcut` for the installer. App name `DesktopAgent`, version taken from the pom, an icon placeholder (`assets/icon.ico`; document how I replace it).
- Include the modules the app needs (check with `jdeps`, and make sure `java.desktop`, `java.net.http`, `jdk.unsupported` if needed and `java.logging` are present). Verify JNativeHook's native library still loads from the packaged app (extraction folder must be writable, fall back to a temp folder under `%APPDATA%\DesktopAgent\`).
- If the hotkey hook fails to register in the packaged app, the GUI must show a clear message ("Safety hotkey could not start, so live tasks are disabled. Your antivirus may be blocking it.") and keep live tasks disabled.
- Write `USER_GUIDE.md` (non-technical): install, get a key, first run, how to run a task, panic key, approval hotkeys, common errors in plain language, privacy notes, what the app cannot do (Administrator windows, multiple monitors, tiny targets, passwords).
- Write `LICENSE` (MIT; put `[YOUR NAME]` as a placeholder) and `THIRD_PARTY_NOTICES.md`. **Check the license of each dependency (Jackson, JNativeHook, JNA, JUnit) and tell me about anything that affects how I may distribute the app.**
- Update `README.md`: build and packaging steps, project layout, the new classes, how to run `--mock-llm`.
- Create `CLEAN_MACHINE_TEST.md`: a checklist for testing on a fresh Windows machine (no Java, no env vars, different display scale), covering: SmartScreen warning, launch, first-run key screen, wrong/empty/revoked key, hotkey registration, Notepad task, Calculator task, panic key, approval overlay Y/N/timeout/Q, window not visible in debug frames, quota-exhausted message, uninstall leaves `%APPDATA%\DesktopAgent` only if the user chooses.
- Add an **Uninstall / Delete my data** menu item that deletes `%APPDATA%\DesktopAgent\` (key, settings, usage, logs) after confirmation.

**Stop after 6c.** Final report: what you verified by running, what only by reading code, and a list of known limitations.

---

## Acceptance (I check these myself)

- [ ] `mvn clean package` passes all tests; no test touches Robot, the mouse, or the network.
- [ ] The API key never appears in any log, file, exception text, or debug frame, and `key.bin` is not readable text.
- [ ] CLI mode behaves as before.
- [ ] GUI first run, Start/Stop, tray Stop, panic key, and approval overlay all work.
- [ ] The GUI never appears in a debug frame, and never takes focus during a run.
- [ ] Focus check blocks typing into the terminal or the app's own window.
- [ ] Quota errors show friendly messages and switch to a fallback model when configured.
- [ ] The packaged app runs on a clean Windows machine with no Java installed.
- [ ] Antivirus/SmartScreen behavior is documented from what I actually observe.
