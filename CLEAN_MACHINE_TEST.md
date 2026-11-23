# Clean Machine Testing Checklist

Use this checklist when validating the `dist/DesktopAgent` packaged application on a brand new, clean Windows machine (no Java installed, no environment variables, default settings).

### Installation & Launch
- [ ] Transfer the `DesktopAgent` folder to the clean machine.
- [ ] Double-click `DesktopAgent.exe`.
- [ ] **SmartScreen**: Observe if Windows Defender SmartScreen blocks it (Expected: Yes, since the .exe is unsigned. Document that users must click "More info" -> "Run anyway").
- [ ] The app launches successfully without a visible background console window.

### First-Run & Key Validation
- [ ] The First-Run Setup dialog appears.
- [ ] **Empty Key**: Clicking "Test key" with an empty field shows "Paste a key first."
- [ ] **Wrong Key**: Entering junk and checking shows "Key rejected by Google".
- [ ] **No Internet**: Disconnect Wi-Fi, click Check, verify it says "Can't reach Google. Check internet."
- [ ] **Valid Key**: Reconnect, enter a valid key, Check, verify it says "Valid key!".
- [ ] **Save Constraints**: Verify the Save button remains disabled until the privacy checkbox is ticked.

### Core Execution
- [ ] Start a simple task: "Open Notepad".
- [ ] Verify the 3-2-1 countdown appears and the main window completely minimizes.
- [ ] Wait for the agent to complete the task.
- [ ] Verify the window restores automatically and displays "DONE".

### Safety & Interrupts
- [ ] Start a long task (e.g. "Calculate 1000 + 500 in Calculator").
- [ ] **Panic Key**: While it is running, press `Ctrl+Alt+Shift+Q`. Verify the agent aborts instantly and the GUI restores showing "ABORTED".
- [ ] **Approval**: In Settings, check "Confirm ALL Actions". Start a task. Verify the red approval overlay appears.
- [ ] **Approve (Y)**: Press `Ctrl+Alt+Shift+Y` and verify the action proceeds.
- [ ] **Deny (N)**: Press `Ctrl+Alt+Shift+N` and verify the action aborts.
- [ ] **Timeout**: Trigger an approval and touch nothing for 30 seconds. Verify it auto-denies.
- [ ] **Debug Frames**: Open `%APPDATA%\DesktopAgent\logs` and `%APPDATA%\DesktopAgent\runs` (if enabled) and verify the GUI window is nowhere to be seen in the screenshots.

### Edge Cases
- [ ] **Quota Exhaustion**: If a quota limit is hit, verify the friendly UI message appears ("Your free quota... is used up").
- [ ] **Hotkey Registration Block**: If you have a strict Antivirus, verify that if JNativeHook is blocked, a clear popup ("Safety hotkey could not start") appears and blocks the run.

### Local Ollama Provider Testing
- [ ] **1. Ollama Not Running**:
  - Stop/close Ollama (or test before installing).
  - Open the gear menu and choose `Provider and API key` (or use the first-run screen), then choose **Ollama**.
  - Click **Check connection**: verify it reports `"Ollama isn't running. Start the Ollama app and try again."` and runs no action.
- [ ] **2. Ollama Running but No Model**:
  - Start Ollama with no vision model pulled yet.
  - Click **Check connection**: verify it displays `"Connected (v...), no models installed. Run: ollama pull <model>"` showing the exact command.
- [ ] **3. Real Model Task Completion**:
  - Pull a vision model (e.g., `ollama pull llama3.2-vision`).
  - Select it in Desktop Agent and run a task: `"Open Notepad"`.
  - Verify the agent executes the task and completes with `"Finished: DONE"`.
- [ ] **4. Timing & Timeouts**:
  - Observe the first step: verify warning `"Loading the model, the first step can take a while."` appears for cold start.
  - Time the full task; verify the wall-clock timeout default (600s) and per-request timeout operate as configured.
- [ ] **5. Ollama Stopped Mid-Task**:
  - Start a task and quit/terminate Ollama while it is running.
  - Verify a clean error is displayed, the task ends, and no action runs from a failed/incomplete response.
- [ ] **6. In-Flight Cancellation (Stop, Tray Stop, Hotkey)**:
  - During a slow local model call, verify the status bar displays `"Waiting for the local model... (elapsed Ns)"`.
  - Test clicking **Stop**, right-clicking the tray icon and selecting **Stop Task**, and pressing **`Ctrl+Alt+Shift+Q`**.
  - Verify each method immediately cancels the active HTTP request, aborts the task as `"Finished: ABORTED"`, and runs zero actions from any partial response.
- [ ] **7. Remote-URL Warning & Confirmation**:
  - In `Settings -> Local Ollama` or first-run setup, enter a non-loopback URL (e.g., `http://192.168.1.100:11434`).
  - Verify a warning dialog appears warning that screenshots will cross the network.
  - Verify saving is blocked until the explicit remote confirmation checkbox is checked.
- [ ] **8. Debug Frames & Screenshot Privacy**:
  - With `"Save Debug Frames"` enabled, run an Ollama task.
  - Check the generated images in `%APPDATA%\DesktopAgent\runs`: verify the Desktop Agent GUI window minimized cleanly and is not visible in any captured frame.
- [ ] **9. Switch Back to Gemini**:
  - Open `Settings -> General`, change Active Provider back to `GEMINI`.
  - Verify `"Calls today"` reappears in the status bar and Gemini tasks continue to work normally.

### Uninstallation
- [ ] Open the gear menu and choose `Delete all my data`.
- [ ] Confirm the deletion.
- [ ] Verify the app exits.
- [ ] Open Explorer and navigate to `%APPDATA%`. Verify the `DesktopAgent` folder is completely gone.
