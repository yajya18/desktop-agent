package com.agent.llm;

import com.agent.llm.ActionRequest.ActionItem;
import com.agent.llm.ActionRequest.ActionType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ActionValidationTest {

    private static ActionRequest of(ActionItem... items) {
        ActionRequest r = new ActionRequest();
        r.actions = new ArrayList<>(List.of(items));
        return r;
    }

    @Test
    public void waitSecondsClampedToZeroToTen() {
        ActionItem neg = new ActionItem(); neg.type = ActionType.WAIT; neg.seconds = -3.0;
        ActionItem big = new ActionItem(); big.type = ActionType.WAIT; big.seconds = 99.0;
        ActionItem nan = new ActionItem(); nan.type = ActionType.WAIT; nan.seconds = Double.NaN;
        ActionRequest r = of(neg, big, nan);
        r.validate(3);
        assertEquals(0.0, r.actions.get(0).seconds);
        assertEquals(10.0, r.actions.get(1).seconds);
        assertEquals(1.0, r.actions.get(2).seconds);
    }

    @Test
    public void scrollClamped() {
        ActionItem s = new ActionItem(); s.type = ActionType.SCROLL; s.amount = -100000;
        ActionRequest r = of(s);
        r.validate(3);
        assertEquals(-ActionRequest.MAX_SCROLL, r.actions.get(0).amount);
    }

    @Test
    public void windowsKeyDetection() {
        ActionItem winR = new ActionItem(); winR.type = ActionType.HOTKEY; winR.keys = List.of("win", "R");
        ActionItem ctrlL = new ActionItem(); ctrlL.type = ActionType.HOTKEY; ctrlL.keys = List.of("CTRL", "L");
        ActionItem win = new ActionItem(); win.type = ActionType.PRESS_KEY; win.key = "WIN";
        ActionItem enter = new ActionItem(); enter.type = ActionType.PRESS_KEY; enter.key = "ENTER";
        assertTrue(winR.usesWindowsKey());
        assertFalse(ctrlL.usesWindowsKey());
        assertTrue(win.usesWindowsKey());
        assertFalse(enter.usesWindowsKey());
    }

    @Test
    public void perMinuteRateLimitIsNotDailyQuota() {
        String rpm = "Max retries exceeded for status 429. Response: {\"error\":{\"message\":\"You exceeded your current quota\"}}";
        String msg = UserMessages.mapError(Provider.GEMINI, "m", new RuntimeException(rpm));
        assertFalse(msg.contains("used up"), msg);

        String daily = "API daily quota exhausted: {...}";
        assertTrue(UserMessages.mapError(Provider.GEMINI, "m", new RuntimeException(daily)).contains("used up"));
    }

    @Test
    public void ollamaNotRunningMessageIsFriendly() {
        String msg = UserMessages.mapError(Provider.OLLAMA, "m",
                new RuntimeException("Ollama isn't running. Start the Ollama app and try again."));
        assertEquals("Ollama isn't running. Start the Ollama app and try again.", msg);
    }
}
