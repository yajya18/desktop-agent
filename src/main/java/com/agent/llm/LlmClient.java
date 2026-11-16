package com.agent.llm;

public interface LlmClient {
    ActionRequest generateContent(String systemPrompt, String taskPrompt, String base64Image);
}
