# Desktop Vision Agent

A Java 17+ desktop automation agent for Windows that uses the Gemini vision model to perform short UI tasks.

## Prerequisites

- Windows 10 or 11
- Java 17 or higher (`JAVA_HOME` properly configured)
- Maven 3.x
- A Google Gemini API Key

## Setup

For a step-by-step walkthrough of the app window, see [USER_GUIDE.md](USER_GUIDE.md).

1. **Get an API Key**: Obtain a free-tier API key from Google AI Studio.
2. **Provide the key** in one of two ways:
   - **GUI:** just launch `java -jar target/desktop-agent.jar`; the setup screen lets you paste the key and keep it encrypted on this PC. No environment variable is needed.
   - **Command line:** set the environment variable. Open a terminal and run:
   ```cmd
   setx GEMINI_API_KEY "your_api_key_here"
   ```
   **Important**: You must open a *new* terminal window after running `setx` for the variable to be recognized.

## Build

Build the shaded JAR using Maven:
```powershell
mvn -q clean package
```

## Running the Agent

### Live Task
To run a specific task with Gemini:
```powershell
java -jar target/desktop-agent.jar --task "Open Notepad and type hello@example.com"
```

To run a task with a local Ollama vision model:
```powershell
java -jar target/desktop-agent.jar --provider ollama --ollama-model llama3.2-vision --task "Open Notepad"
```

### Interactive Mode
To start a prompt loop where you can enter multiple tasks:
```powershell
java -jar target/desktop-agent.jar
```
Type a task and press Enter. Type `exit` to quit.

## Safety & The Panic Key

This agent takes control of your mouse and keyboard. 
**At any time, press `Ctrl+Alt+Shift+Q` to instantly abort the agent.**
This global hotkey is registered via JNativeHook and will stop execution immediately.

If an action is considered risky (e.g., deleting files, submitting forms), the agent will display a focus-free, always-on-top approval prompt. 
- Press `Ctrl+Alt+Shift+Y` to allow.
- Press `Ctrl+Alt+Shift+N` to deny (it will automatically deny after 30 seconds).

## Flags

- `--provider <gemini|ollama>`: Choose model provider (default: `gemini`).
- `--task <task>`: Run a specific task.
- `--dry-run`: Run the observe-think-act loop, but only log the actions instead of executing them.
- `--confirm-all`: Prompt for approval before *every* action, not just risky ones.
- `--model <model>`: Specify the Gemini model to use (default: `gemini-3.5-flash`).
- `--ollama-url <url>`: Ollama server base URL (default: `http://localhost:11434`).
- `--ollama-model <model>`: Ollama model name (e.g. `llama3.2-vision`).
- `--num-ctx <N>`: Context window size for Ollama (default: 8192).
- `--ollama-timeout <N>`: Request timeout in seconds for Ollama calls (default: 300).
- `--thinking-level <level>`: Set the Gemini thinking level (minimal, low, medium, high). Default is `low`.
- `--max-iterations <N>`: Maximum observe-think-act loops (default: 8, hard cap: 10).
- `--timeout-seconds <N>`: Maximum wall-clock time per task (default: 120 for Gemini, 600 for Ollama).
- `--min-call-interval <N>`: Minimum seconds between API calls to avoid rate limits (default: 6 for Gemini, 0 for Ollama).
- `--grid <cols>x<rows>`: The grid overlay size (default: 16x9).
- `--countdown <N>`: Seconds to wait before starting a live task, giving you time to minimize the terminal (default: 5).
- `--no-debug-frames`: Disable saving annotated screenshots to `%APPDATA%\DesktopAgent\runs`.
- `--fallback-models <a,b>`: Gemini models to switch to when the current model's daily quota is used up.
- `--ollama-fallback-models <a,b>`: Local Ollama models to try when the configured model is missing or too large.

`--task` exits with code 0 when the task finishes (or the dry run completes) and 1 otherwise. Invalid numbers (for example `--timeout-seconds 2m`) are rejected with an error instead of silently becoming 0.

### Utility Commands
- `--check-ollama`: Checks Ollama connection, version, installed models, and whether the configured model is installed.
- `--list-models`: Lists available models for the active provider (`--provider gemini` or `--provider ollama`).
- `--benchmark-ollama <png>`: Runs a 3-call latency benchmark against Ollama with a saved screenshot (requires `--task`). Executes no actions.
- `--snapshot`: Captures the screen, applies the grid, and saves it to `%APPDATA%\DesktopAgent\runs` (no LLM call).
- `--calibrate`: Moves the cursor to key calibration points (no clicking).
- `--demo-notepad`: Hardcoded demo that opens Notepad and types text (no LLM call).
- `--panic-test`: Moves the mouse in a slow circle for 30 seconds so you can safely test the `Ctrl+Alt+Shift+Q` hotkey.
- `--offline-image <png>`: Use with `--task` to simulate an agent step on a pre-captured image (works with Gemini and Ollama).
- `--mock-llm <file.json>`: Runs the agent using a predefined sequence of JSON actions instead of calling Google's API (useful for safe testing). Use with `--dry-run` to print actions instead of executing them.

## Building and Packaging

**Standard Build (JAR only):**
```powershell
mvn clean package
```
This produces `target/desktop-agent.jar`.

**Windows Packaged App (.exe/app-image):**
Run the packaging script using PowerShell (requires `jpackage` bundled with JDK 21+):
```powershell
.\package-windows.ps1
```
This will build an isolated app-image in `dist/DesktopAgent/` containing its own embedded Java runtime. It runs as a native Windows GUI application without a console window.

## Project Structure

* `src/main/java/com/agent/core/`: Main engine (`AgentController`, `SafetyGuard`, CLI `Main`).
* `src/main/java/com/agent/executor/`: Native interactions (`OsExecutionEngine`, `FocusChecker`).
* `src/main/java/com/agent/llm/`: Vision API integration (`VisionLlmClient`, `MockLlmClient`, `UsageTracker`).
* `src/main/java/com/agent/config/`: Configuration mapping (`AppConfig`, `Settings`, `KeyStore`).
* `src/main/java/com/agent/gui/`: Swing UI elements (`GuiStarter`, `MainFrame`, `FirstRunDialog`, `SettingsDialog`).
* `samples/`: Mock JSON payloads used for testing `--mock-llm`.
* `%APPDATA%\DesktopAgent\`: Directory where encrypted API keys (`key.bin`), application settings, daily usage metrics, and rotated logs (`logs\`) are stored. It also holds annotated screenshots and debug frames (`runs\`) and the newest 200 raw Gemini request/response dumps (`logs\api\`).

## Windows Setup Pitfalls

- **`JAVA_HOME` path**: Ensure your `JAVA_HOME` environment variable points to the JDK root folder (e.g., `C:\Program Files\Java\jdk-21`), **not** ending in `\bin`.
- **New Terminal for `setx`**: The `setx` command modifies the persistent registry. Any currently open terminals will not see the new variable. You must close and open a new terminal.
- **Model IDs**: When using the `--model` flag, you must use the exact internal model ID (like `gemini-3.5-flash`), not the friendly display name. You can find these IDs using the `--list-models` flag.
- **503 / Overloaded Models**: The free tier models often return HTTP 503 (Service Unavailable) when overloaded. The agent will automatically retry with exponential backoff.
- **Administrator Terminals**: Do **not** run the agent from an Administrator (elevated) terminal. If you do, the agent will not be able to interact with lower-privileged windows correctly, and vice versa.
- **Privacy**: **Screenshots are uploaded to Google.** On the free tier, Google may use these images to train their models. Do not use this agent on screens displaying sensitive, personal, or confidential information.

## Troubleshooting

- **Agent clicks but nothing happens**: The target window might be running as Administrator. A normal Java process cannot click on elevated windows.
- **429 Quota Errors**: The Gemini free tier has strict requests-per-minute (RPM) and requests-per-day (RPD) limits. If you exhaust your daily quota, the agent will stop. Wait until the next day or use a paid tier key.
- **Action blocked by Focus Checker**: If the active foreground window becomes a Console or the agent itself during a typing action, it aborts the action to prevent typing garbage into your terminal.

## Testing with Local Ollama (and Fake Ollama Server)

The agent supports running local vision models via Ollama (`--provider ollama`).

For developer testing without needing Ollama or downloading any models, a dev-only lightweight fake server is provided in `tools/FakeOllamaServer.java` (uses built-in JDK `com.sun.net.httpserver`, no external dependencies, and is excluded from the shaded JAR and packaged app).

### Starting the Fake Server
In a separate terminal window, run:
```powershell
java tools\FakeOllamaServer.java
```
By default, it listens on `127.0.0.1:11434`, advertises version `0.5.4`, exposes model `fake-vision:latest` with vision support, and logs each request (only the image size, never the image data).

### Options
- `[port]` or `--port <N>`: Listen on a custom port (default: `11434`).
- `--delay <seconds>`: Simulate a slow local model (applies to every `/api/chat` call; useful for testing timeouts and cancellation via `Ctrl+Alt+Shift+Q`).
- `--mode <ok|truncated|invalid-json|not-found|oom>`:
  - `ok`: Returns valid stateful structured actions from the active `--script` (default).
  - `truncated`: Simulates token truncation with `done_reason: length`.
  - `invalid-json`: Simulates malformed model text output.
  - `not-found`: Simulates an HTTP 404 model-not-installed error.
  - `oom`: Simulates an HTTP 500 model out-of-memory error.
- `--script <default|launch-notepad>` (when `--mode ok`; call counter resets on server restart):
  - `default`: First `/api/chat` call returns `WAIT` (`seconds=1`), every later call returns `DONE` (`message="Fake task done"`). Never clicks, types, or launches apps.
  - `launch-notepad`: Call 1 returns `LAUNCH_APP notepad`, call 2 returns `WAIT` (`seconds=1`), call 3+ returns `DONE` (`message="Fake task done"`).

### Testing DesktopAgent with the Fake Server
- **Check connection & vision support:**
  ```powershell
  java -jar target\desktop-agent.jar --check-ollama
  ```
- **List models:**
  ```powershell
  java -jar target\desktop-agent.jar --provider ollama --list-models
  ```
- **Dry-run task (no actions executed):**
  ```powershell
  java -jar target\desktop-agent.jar --provider ollama --ollama-model fake-vision:latest --dry-run --task "Wait and finish"
  ```
- **Test a real Notepad launch sequence:**
  ```powershell
  java tools\FakeOllamaServer.java --script launch-notepad
  ```

## Known Limitations

- Primary monitor only; multi-monitor setups and virtual desktops are not supported.
- The grid resolution is crude for tiny UI elements.
- Non-text clipboard content is overwritten during `TYPE_TEXT` actions.


