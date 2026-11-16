package com.agent.llm;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.io.IOException;
import java.util.List;

public class MockLlmClient implements LlmClient {
    private final List<ActionRequest> cannedResponses;
    private int callCount = 0;

    public MockLlmClient(String jsonFilePath) {
        ObjectMapper mapper = new ObjectMapper();
        try {
            cannedResponses = mapper.readValue(new File(jsonFilePath), new TypeReference<List<ActionRequest>>() {});
        } catch (IOException e) {
            throw new RuntimeException("Failed to load mock responses from " + jsonFilePath, e);
        }
    }

    @Override
    public ActionRequest generateContent(String systemPrompt, String taskPrompt, String base64Image) {
        System.out.println("[MOCK] LLM call requested.");
        if (callCount < cannedResponses.size()) {
            return cannedResponses.get(callCount++);
        }
        
        // If out of canned responses, return DONE
        ActionRequest fallback = new ActionRequest();
        fallback.reason = "Mock out of responses, auto-done.";
        fallback.actions = new java.util.ArrayList<>();
        ActionRequest.ActionItem doneItem = new ActionRequest.ActionItem();
        doneItem.type = ActionRequest.ActionType.DONE;
        fallback.actions.add(doneItem);
        return fallback;
    }
}
