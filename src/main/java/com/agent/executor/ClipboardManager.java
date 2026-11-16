package com.agent.executor;

import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.event.KeyEvent;

public class ClipboardManager {
    
    public void pasteText(String text, Robot robot) {
        Clipboard clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
        String oldText = null;
        boolean wasText = false;
        
        try {
            Transferable contents = clipboard.getContents(null);
            if (contents != null && contents.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                oldText = (String) contents.getTransferData(DataFlavor.stringFlavor);
                wasText = true;
            }
        } catch (Exception e) {
            System.err.println("Warning: Could not read previous clipboard content: " + e.getMessage());
        }
        
        if (!wasText) {
            System.err.println("Warning: Previous clipboard content was not text and cannot be restored.");
        }
        
        setClipboardWithRetry(clipboard, text);
        
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        robot.keyPress(KeyEvent.VK_CONTROL);
        robot.keyPress(KeyEvent.VK_V);
        robot.keyRelease(KeyEvent.VK_V);
        robot.keyRelease(KeyEvent.VK_CONTROL);
        
        try {
            Thread.sleep(150);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        if (wasText && oldText != null) {
            setClipboardWithRetry(clipboard, oldText);
        }
    }

    private void setClipboardWithRetry(Clipboard clipboard, String text) {
        StringSelection selection = new StringSelection(text);
        for (int i = 0; i < 3; i++) {
            try {
                clipboard.setContents(selection, selection);
                return;
            } catch (IllegalStateException e) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
        System.err.println("Failed to set clipboard after retries.");
    }
}
