package com.agent.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.util.Iterator;

import static org.junit.jupiter.api.Assertions.*;

public class OllamaSchemaTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    public void testSchemaStructure() {
        ObjectNode schema = OllamaSchema.buildSchema();
        assertEquals("object", schema.get("type").asText());

        JsonNode properties = schema.get("properties");
        assertNotNull(properties);

        // Verify actions is FIRST property
        Iterator<String> fieldNames = properties.fieldNames();
        assertTrue(fieldNames.hasNext());
        assertEquals("actions", fieldNames.next());
        assertTrue(fieldNames.hasNext());
        assertEquals("reason", fieldNames.next());

        JsonNode actions = properties.get("actions");
        assertEquals("array", actions.get("type").asText());

        JsonNode item = actions.get("items");
        assertEquals("object", item.get("type").asText());

        JsonNode itemProps = item.get("properties");
        assertEquals("string", itemProps.get("type").get("type").asText());
        assertEquals("integer", itemProps.get("mark").get("type").asText());
        assertEquals("number", itemProps.get("offsetX").get("type").asText());
        assertEquals("number", itemProps.get("offsetY").get("type").asText());
        assertEquals("string", itemProps.get("text").get("type").asText());
        assertEquals("string", itemProps.get("key").get("type").asText());
        assertEquals("array", itemProps.get("keys").get("type").asText());
        assertEquals("string", itemProps.get("app").get("type").asText());
        assertEquals("number", itemProps.get("seconds").get("type").asText());
        assertEquals("integer", itemProps.get("amount").get("type").asText());
        assertEquals("string", itemProps.get("message").get("type").asText());
        assertEquals("boolean", itemProps.get("risky").get("type").asText());

        JsonNode required = item.get("required");
        assertTrue(required.isArray());
        assertEquals("type", required.get(0).asText());
    }

    @Test
    public void testSharedValidationCompatibility() throws Exception {
        // Valid document
        String validJson = """
        {
          "actions": [
            {"type": "LAUNCH_APP", "app": "notepad"},
            {"type": "WAIT", "seconds": 2.0},
            {"type": "DONE", "message": "all done"}
          ],
          "reason": "opening notepad"
        }
        """;

        ActionRequest req = mapper.readValue(validJson, ActionRequest.class);
        assertDoesNotThrow(() -> req.validate(3));
        assertEquals(3, req.actions.size());
        assertEquals(ActionRequest.ActionType.LAUNCH_APP, req.actions.get(0).type);

        // Action without type: dropped by validate
        String invalidJson = """
        {
          "actions": [
            {"app": "notepad"}
          ]
        }
        """;
        ActionRequest reqInvalid = mapper.readValue(invalidJson, ActionRequest.class);
        reqInvalid.validate(3);
        assertEquals(0, reqInvalid.actions.size());

        // Invalid document: DONE not last
        String doneNotLast = """
        {
          "actions": [
            {"type": "DONE"},
            {"type": "WAIT", "seconds": 1.0}
          ]
        }
        """;
        ActionRequest reqDone = mapper.readValue(doneNotLast, ActionRequest.class);
        reqDone.validate(3);
        // Trims actions after DONE
        assertEquals(1, reqDone.actions.size());
        assertEquals(ActionRequest.ActionType.DONE, reqDone.actions.get(0).type);
    }
}
