package com.agent.llm;

import org.junit.jupiter.api.Test;
import java.io.File;
import java.nio.file.Files;
import static org.junit.jupiter.api.Assertions.*;

public class MockLlmClientTest {

    @Test
    public void testMockLlmClient() throws Exception {
        // Create a temporary mock JSON file
        String json = "[\n" +
                "  {\n" +
                "    \"reason\": \"Step 1\",\n" +
                "    \"actions\": [{\"type\": \"WAIT\", \"seconds\": 1.0}]\n" +
                "  },\n" +
                "  {\n" +
                "    \"reason\": \"Step 2\",\n" +
                "    \"actions\": [{\"type\": \"DONE\"}]\n" +
                "  }\n" +
                "]";
        File tempFile = File.createTempFile("mock", ".json");
        Files.writeString(tempFile.toPath(), json);

        MockLlmClient client = new MockLlmClient(tempFile.getAbsolutePath());

        // First call
        ActionRequest req1 = client.generateContent("sys", "task", "img");
        assertEquals("Step 1", req1.reason);
        assertEquals(1, req1.actions.size());
        assertEquals(ActionRequest.ActionType.WAIT, req1.actions.get(0).type);

        // Second call
        ActionRequest req2 = client.generateContent("sys", "task", "img");
        assertEquals("Step 2", req2.reason);
        assertEquals(1, req2.actions.size());
        assertEquals(ActionRequest.ActionType.DONE, req2.actions.get(0).type);

        // Third call (exhausted, should return auto-done)
        ActionRequest req3 = client.generateContent("sys", "task", "img");
        assertEquals("Mock out of responses, auto-done.", req3.reason);
        assertEquals(1, req3.actions.size());
        assertEquals(ActionRequest.ActionType.DONE, req3.actions.get(0).type);

        tempFile.delete();
    }
}
