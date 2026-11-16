# Desktop Agent - User Guide

Welcome to Desktop Agent! This application uses Google's Gemini Vision AI to safely navigate your desktop, click buttons, and type text to accomplish tasks you give it.

## Getting Started

1. **Get an API Key**:
   - Go to [Google AI Studio](https://aistudio.google.com/apikey).
   - Sign in with your Google account and click **Create API Key**.
   - Copy the key.

2. **First Run**:
   - Double-click the `DesktopAgent` application.
   - You will be greeted by the first-run setup screen.
   - Paste your API key into the field and click **Check key**.
   - Read and accept the privacy notice, then click **Save & Continue**.

## Running a Task

1. Type your desired instruction in the **Task** box (e.g., "Open Notepad and type Hello World").
2. Before clicking Start, ensure the window or app you want the agent to use is visible or easily reachable.
3. Click **Start**.
4. The app will show a 3-second countdown and then disappear. **Do not move your mouse** while the agent is working!
5. The agent will take screenshots, analyze them, and move your mouse or type automatically.
6. When finished, the window will pop back up.

## Safety & Stopping

The agent is designed with strict safety guardrails.

* **Panic Key**: At any time, press **`Ctrl + Alt + Shift + Q`**. This will instantly abort the agent and stop all mouse/keyboard actions.
* **Tray Icon**: While the agent is running, you can right-click the blue tray icon in your Windows taskbar and select **Stop Task**.
* **Approvals**: For risky actions (like pressing Enter, Delete, or saving files), a red overlay will appear.
  * Press **`Ctrl + Alt + Shift + Y`** to Allow.
  * Press **`Ctrl + Alt + Shift + N`** to Deny.

## Privacy Notice
**Screenshots of your screen are sent to Google.** On the free API tier, Google may use these images to improve its models.
* **Do not use this app on screens containing passwords, bank details, or private messages.**
* Always close sensitive windows before running a task.

## What the App Cannot Do
* **Administrator Windows**: The agent cannot interact with windows running as Administrator (e.g., Task Manager or UAC prompts) unless you run the agent itself as an Administrator.
* **Multiple Monitors**: The agent currently only sees and interacts with your primary monitor.
* **Tiny Targets**: Very small icons or text might be misclicked.
* **Passwords**: The agent cannot bypass security screens or solve captchas.

## Common Errors
* **"Key rejected by Google"**: Your API key was mistyped or revoked. Go to `File -> Change API Key`.
* **"Safety hotkey could not start"**: Your antivirus might be blocking the app from reading the keyboard. The app will disable live tasks to protect you.
* **"Action blocked by Focus Checker"**: You accidentally clicked into the agent's own window or a terminal while it was trying to type. The agent will retry.

## Using a Local Model (Ollama)

Desktop Agent supports running vision models locally on your PC using **Ollama** instead of sending screenshots to Google Gemini.

> **Testing Status**: The Ollama provider has been tested against a simulated server, and testing with a real model is still pending. (I will update this line myself after testing.)

### What is Ollama?
Ollama is a separate, open-source program that runs large language and vision models directly on your local machine. When using Ollama on `localhost`:
* **Complete Privacy**: Screenshots stay on your PC and are never sent to Google or external cloud servers.
* **No API Key**: No accounts or cloud API keys are required.

### 1. Install Ollama
Download and install the Windows version from [ollama.com](https://ollama.com). Ensure the Ollama app is running in your Windows system tray.

### 2. Download a Vision Model
To automate desktop tasks, Desktop Agent requires a **vision-capable** model.
Open a terminal (PowerShell or Command Prompt) and run:
```powershell
ollama pull <model>
```
Visit [ollama.com/library](https://ollama.com/library) and filter for models with vision support to find available options. Do not use text-only models, as the agent relies on visual screenshot analysis.

### 3. Choosing Ollama in the App
* **First Run**: Choose **Local Ollama (runs on this PC, no key)** on the setup screen. Click **Check connection** to verify Ollama is reachable, pick your downloaded vision model from the dropdown, accept the local privacy notice, and click **Save & Continue**.
* **Existing Installation**: Open `File -> Settings`, select the **General** tab to change the Active Provider to `Ollama`, and configure your settings on the **Local Ollama** tab.

### Expectations & Performance
* **Accuracy & Speed**: Local models running on consumer hardware are typically slower and less accurate than large cloud models like Gemini.
* **Hardware Requirements**: Local vision models require a capable PC or dedicated GPU for practical inference speeds.
* **Cold Starts**: The first step of a task will take significantly longer because Ollama must load the model weights into memory. The app will notify you: *"Loading the model, the first step can take a while."*
* **Remote URLs**: If you point Desktop Agent to an Ollama server running on another PC on your local network (non-loopback IP/hostname), screenshots will travel across the local network to that machine. The app displays an explicit warning and requires confirmation before connecting to remote hosts.

### Troubleshooting Friendly Error Messages
* **"Ollama isn't running. Start the Ollama app and try again."**: The Ollama service is stopped or port 11434 is blocked. Launch the Ollama app from the Start menu or run `ollama serve` in a terminal.
* **"Model '<name>' isn't installed. Run: ollama pull <name>"**: The configured model has not been downloaded yet. Run the exact `ollama pull` command indicated in a terminal.
* **"This model is too large for this PC. Choose a smaller model."**: Your system ran out of RAM or GPU VRAM trying to allocate the model. Choose a smaller model or one with higher quantization from [ollama.com/library](https://ollama.com/library).
* **"The local model took too long. Try a smaller model, a smaller image width, or raise the timeout."**: Model inference exceeded the request timeout. You can increase the timeout in `Settings -> Local Ollama`, decrease the maximum image width, or switch to a faster model.
* **"Ollama model output was truncated. Try a simpler task or smaller prompt."**: The model exceeded its generation token limit before finishing a valid action response.
