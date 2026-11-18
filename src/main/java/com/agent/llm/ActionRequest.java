package com.agent.llm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.ArrayList;

@JsonIgnoreProperties(ignoreUnknown = true)
public class ActionRequest {
    public String reason;
    public List<ActionItem> actions;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ActionItem {
        public ActionType type;
        public Integer mark;
        public Double offsetX;
        public Double offsetY;
        public String text;
        public String key;
        public List<String> keys;
        public String app;
        public Double seconds;
        public Integer amount;
        public String message;
        public Boolean risky;

        /**
         * True for keyboard actions that use the Windows key (e.g. WIN+R opens the Run box),
         * which could launch programs outside the app allowlist. These always need the
         * user's approval, whatever the model put in {@code risky}.
         */
        public boolean usesWindowsKey() {
            if (type == ActionType.PRESS_KEY) {
                return isWinKey(key);
            }
            if (type == ActionType.HOTKEY && keys != null) {
                for (String k : keys) {
                    if (isWinKey(k)) return true;
                }
            }
            return false;
        }

        private static boolean isWinKey(String k) {
            if (k == null) return false;
            String u = k.trim().toUpperCase();
            return u.equals("WIN") || u.equals("WINDOWS") || u.equals("META") || u.equals("SUPER");
        }
    }

    /** Largest scroll step accepted from the model, in wheel notches. */
    public static final int MAX_SCROLL = 20;

    public enum ActionType {
        CLICK_MARK, DOUBLE_CLICK_MARK, RIGHT_CLICK_MARK,
        TYPE_TEXT, PRESS_KEY, HOTKEY, LAUNCH_APP,
        SCROLL, WAIT, DONE, FAIL
    }

    public void validate(int maxActions) {
        if (actions == null) {
            actions = new ArrayList<>();
            return;
        }

        List<ActionItem> validActions = new ArrayList<>();
        boolean terminalFound = false;

        for (ActionItem action : actions) {
            if (action.type == null) {
                System.err.println("Warning: Action without type dropped.");
                continue;
            }

            // Clamp WAIT seconds to [0, 10]
            if (action.type == ActionType.WAIT && action.seconds != null) {
                double s = action.seconds;
                action.seconds = Double.isNaN(s) ? 1.0 : Math.max(0.0, Math.min(10.0, s));
            }

            // Clamp SCROLL amount
            if (action.type == ActionType.SCROLL && action.amount != null) {
                action.amount = Math.max(-MAX_SCROLL, Math.min(MAX_SCROLL, action.amount));
            }

            // Reject empty TYPE_TEXT
            if (action.type == ActionType.TYPE_TEXT && (action.text == null || action.text.isEmpty())) {
                System.err.println("Warning: TYPE_TEXT action with empty text dropped.");
                continue;
            }
            
            // Check required fields
            if ((action.type == ActionType.CLICK_MARK || action.type == ActionType.DOUBLE_CLICK_MARK || action.type == ActionType.RIGHT_CLICK_MARK) && action.mark == null) {
                throw new RuntimeException("Missing required field 'mark' for " + action.type);
            }
            if (action.type == ActionType.PRESS_KEY && (action.key == null || action.key.isEmpty())) {
                throw new RuntimeException("Missing required field 'key' for " + action.type);
            }
            if (action.type == ActionType.HOTKEY && (action.keys == null || action.keys.isEmpty())) {
                throw new RuntimeException("Missing required field 'keys' for " + action.type);
            }
            if (action.type == ActionType.LAUNCH_APP && (action.app == null || action.app.isEmpty())) {
                throw new RuntimeException("Missing required field 'app' for " + action.type);
            }

            validActions.add(action);

            if (action.type == ActionType.DONE || action.type == ActionType.FAIL) {
                terminalFound = true;
                break; // Drop actions after DONE/FAIL
            }
            
            if (validActions.size() >= maxActions) {
                break; // Trim to max actions
            }
        }

        this.actions = validActions;
    }
}
