package com.agent.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.*;

public class ActionRequestTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    public void testValidJsonParsing() throws Exception {
        String json = "{\n" +
                "  \"actions\": [\n" +
                "    {\"type\": \"CLICK_MARK\", \"mark\": 42, \"offsetX\": -0.2, \"offsetY\": 0.1},\n" +
                "    {\"type\": \"TYPE_TEXT\", \"text\": \"hello\"}\n" +
                "  ],\n" +
                "  \"reason\": \"Typing hello\"\n" +
                "}";
        
        ActionRequest req = mapper.readValue(json, ActionRequest.class);
        assertEquals("Typing hello", req.reason);
        assertEquals(2, req.actions.size());
        assertEquals(ActionRequest.ActionType.CLICK_MARK, req.actions.get(0).type);
        assertEquals(42, req.actions.get(0).mark);
        assertEquals(-0.2, req.actions.get(0).offsetX);
        assertEquals(0.1, req.actions.get(0).offsetY);
        
        req.validate(3);
        assertEquals(2, req.actions.size());
    }

    @Test
    public void testUnknownTypeThrows() {
        String json = "{\"actions\": [{\"type\": \"JUMP\"}]}";
        assertThrows(Exception.class, () -> mapper.readValue(json, ActionRequest.class));
    }

    @Test
    public void testDoneMustBeLast() {
        ActionRequest req = new ActionRequest();
        req.actions = new ArrayList<>();
        
        ActionRequest.ActionItem a1 = new ActionRequest.ActionItem();
        a1.type = ActionRequest.ActionType.DONE;
        req.actions.add(a1);
        
        ActionRequest.ActionItem a2 = new ActionRequest.ActionItem();
        a2.type = ActionRequest.ActionType.WAIT;
        req.actions.add(a2);
        
        req.validate(3);
        
        // Actions after DONE should be dropped
        assertEquals(1, req.actions.size());
        assertEquals(ActionRequest.ActionType.DONE, req.actions.get(0).type);
    }

    @Test
    public void testTooManyActionsTruncated() {
        ActionRequest req = new ActionRequest();
        req.actions = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ActionRequest.ActionItem a = new ActionRequest.ActionItem();
            a.type = ActionRequest.ActionType.WAIT;
            req.actions.add(a);
        }
        
        req.validate(3);
        assertEquals(3, req.actions.size());
    }

    @Test
    public void testRequiredFields() {
        ActionRequest req = new ActionRequest();
        req.actions = new ArrayList<>();
        
        ActionRequest.ActionItem a1 = new ActionRequest.ActionItem();
        a1.type = ActionRequest.ActionType.CLICK_MARK;
        req.actions.add(a1); // Missing mark
        
        assertThrows(RuntimeException.class, () -> req.validate(3));
    }
}
