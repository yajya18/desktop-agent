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
    }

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

            // Cap WAIT seconds
            if (action.type == ActionType.WAIT && action.seconds != null) {
                action.seconds = Math.min(10.0, action.seconds);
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
