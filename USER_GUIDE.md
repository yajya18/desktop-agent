# Desktop Agent: User Guide

You type a task such as "Open Calculator and work out 18% of 240". Desktop Agent takes a screenshot, sends it to a vision model, and then moves the mouse and types to carry out the task. It repeats this until the task is done, the model gives up, or you stop it. It runs on Windows only.

## 1. What you need

- Windows 10 or 11
- JDK 17 or newer, and Maven 3.x (to build the app once)
- Either a free Google Gemini API key, or Ollama with a vision model (see section 3)

## 2. Get and build the app

The repository doesn't include a ready-made program, so build it once:

```powershell
git clone https://github.com/yajya18/desktop-agent.git
cd desktop-agent
mvn clean package
```

This creates `target\desktop-agent.jar` and `target\jnativehook-2.2.2.jar`. **Keep both files in the same folder.** The second one powers the emergency-stop hotkey.

**Optional: a normal Windows app.** `package-windows.ps1` builds `dist\DesktopAgent\` with its own Java runtime and no console window. It needs a JDK 21 or newer that includes `jpackage`. The script looks for JDK 21 in a few default install locations, so on another PC set `JAVA_HOME` to your own JDK first.

## 3. Choose where screenshots go

| | Google Gemini | Ollama |
|---|---|---|
| Screenshots | **Sent to Google** | **Stay on your PC** |
| Quality | Faster, more accurate | Slower, less accurate |
| You need | A free key from [Google AI Studio](https://aistudio.google.com/apikey) | [Ollama](https://ollama.com), then `ollama pull <vision-model>` |

For Ollama the model must be able to see images; text-only models won't work. Find options at [ollama.com/library](https://ollama.com/library).

> **Testing status:** the Ollama provider has been tested against a simulated server. Testing with a real model is still pending.

## 4. First launch

```powershell
java -jar target\desktop-agent.jar
```

A setup screen asks where screenshots should go. It is skipped if the `GEMINI_API_KEY` environment variable is already set.

**Gemini**
1. Paste your key and click **Test key**.
2. Tick "I understand screenshots of my screen go to Google".
3. Leave **Remember this key on this PC** ticked to keep it. Untick it to use the key only until you close the app.
4. Click **Continue**.

**Ollama**
1. Check the address (default `http://localhost:11434`) and click **Check**.
2. Pick a model marked "(vision)".
3. Tick the privacy box and click **Continue**.

A remembered key is encrypted with your Windows login and stored in `%APPDATA%\DesktopAgent`.

## 5. Your first run: try Dry run

On the **Ready** screen, tick **Dry run**. The window stays open and nothing is clicked or typed.

1. Type a task, for example `Open Notepad and type hello`.
2. Press Enter or click **Start**.
3. You'll see one step: what the model saw and what it would do.

Then untick Dry run for a real run:

1. Click **Start**. A 3-second countdown ("Hands off the mouse") appears. Press Esc to cancel.
2. The window minimizes and the agent works. **Don't touch the mouse or keyboard.**
3. When it finishes, the window comes back with a result banner.

## 6. While it runs

- **Run timeline:** one block per step, showing the model's reason, each action (with a tick and timing once done) and a thumbnail of the gridded screenshot the model saw. **Raw log** switches to plain text.
- **Safety panel (right side):** shows Live or Dry run, the stop keys, meters for steps, actions and time, what it asks before doing, and the apps it may open.
- **Result banner:** shows how the run ended, with **New task** and **Run again**.
- **Ready screen:** also shows a card for your last run.

## 7. Staying in control

| Key | What it does |
|---|---|
| **Ctrl+Alt+Shift+Q** | Stops everything immediately, even when minimized |
| **Ctrl+Alt+Shift+Y** | Allow the action being asked about |
| **Ctrl+Alt+Shift+N** | Deny it |

- The orange **Stop** button replaces Start while a task runs. The tray icon's **Stop task** also works.
- Before a risky action, a dark bar appears at the top of the screen showing the action and why. It denies itself after 30 seconds.
- **Windows-key shortcuts** (such as WIN+R) always ask for approval, because they can start any program.
- The agent can only launch these apps: `notepad`, `calc`, `mspaint`, `chrome`, `msedge`, `explorer`.
- Each task stops by itself after the step, action or time limit.

## 8. Writing good tasks

- Keep it to a few steps and name the app: "In Notepad, type my address and save it as address.txt on the Desktop".
- Close private windows first. The model sees everything on your screen.
- **Never** ask it to log in, pay, or delete important files, and don't run it where passwords or private messages are visible.

## 9. Settings

Open the gear menu and choose **Settings**.

- **General:** model provider, grid size (default 16x9), and whether to save each screenshot to disk.
- **Safety:** most steps per task (1 to 10), whether to ask before risky actions or before every action, and a hotkey reference.
- **Google Gemini:** model, backup models (used when the daily quota runs out), time limit per task and thinking level.
- **Local Ollama:** server address, vision model, backup local models, context window, wait per step, screenshot width, temperature, and an optional Gemini fallback. The fallback is off by default and always asks first.

The gear menu also has **Provider and API key**, **Open logs folder**, **Forget saved API key** and **Delete all my data**.

## 10. Free-tier limits

Each step is one Gemini call. By default the app waits 6 seconds between calls and stops using a model after 20 calls in a day. A task usually takes 2 to 8 calls, so a free key covers a handful of tasks per day. The status bar at the bottom shows today's count. If you run out, add a backup model in Settings or try again tomorrow.

## 11. Command line (optional)

```powershell
java -jar target\desktop-agent.jar --task "Open Notepad and type hello"
java -jar target\desktop-agent.jar --dry-run --task "Open Calculator"
java -jar target\desktop-agent.jar --provider ollama --ollama-model llama3.2-vision --task "Open Notepad"
```

- Run `--help` for every option. Handy ones are `--confirm-all`, `--max-iterations`, `--grid` and `--check-ollama`.
- Without `--task` you get an interactive prompt. Type `exit` to quit.
- Bad numbers (for example `--timeout-seconds 2m`) are rejected with an error.
- The exit code is 0 if the task finished (or a dry run completed) and 1 otherwise.

You can also keep defaults in a `config.local.properties` file in the folder you run from. Keys include `gemini.api.key`, `agent.provider`, `max.iterations`, `timeout.seconds` and `app.allowlist`.

## 12. Where things are stored

Everything is in `%APPDATA%\DesktopAgent`:

| Item | What it is |
|---|---|
| `key.bin` | Your encrypted API key |
| `settings.json` | Your settings |
| `usage.json` | Daily Gemini call counts |
| `logs\` | App logs (`logs\api\` keeps the latest 200 raw Gemini request and response files) |
| `runs\` | Saved screenshots, only if you turned that on |

Only one copy of the app can run at a time. To remove everything, use **Delete all my data** in the gear menu.

## 13. Privacy

**With Gemini, screenshots of your screen are sent to Google.** On the free tier, Google may use them to improve its products. With Ollama on this PC, they stay on your PC. If you point Ollama at another computer, screenshots travel over your network to it, and the app asks you to confirm that first.

## 14. Troubleshooting

| You see | What to do |
|---|---|
| "Safety hotkey could not start" | Antivirus is probably blocking the keyboard hook. Live runs stay disabled, but Dry run still works. |
| "Google rejected this key" | Copy the whole key again from Google AI Studio. |
| "Your free quota … is used up" | Wait until tomorrow, pick another model, or add a backup model in Settings. |
| "Ollama isn't running" | Start the Ollama app, then click **Check** in Settings. |
| "Model isn't installed" | Run the `ollama pull …` command shown in the message. |
| "Too large for this PC" or "took too long" | Use a smaller model, lower the screenshot width, or raise the wait per step. |
| "Action blocked by Focus Checker" | You clicked into the agent's own window or a terminal while it was typing. It retries; stay hands-off. |
| It clicks the wrong thing | Name the app, use a bigger target, or try a finer grid. |
| Result says "Stuck" | The screen stopped changing. Rephrase the task or split it up. |
| "Desktop Agent is already running" | Close the other copy first. |

## 15. What it can't do

- It only sees your **primary monitor**.
- It can't control windows running as **Administrator** (Task Manager, UAC prompts) unless you run the agent as Administrator too.
- Very small icons and text are easy to miss.
- It can't solve captchas or get past security screens.
