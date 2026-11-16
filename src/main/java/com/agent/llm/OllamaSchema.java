package com.agent.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Arrays;

public class OllamaSchema {
    private static final ObjectMapper mapper = new ObjectMapper();

    public static ObjectNode buildSchema() {
        ObjectNode schema = mapper.createObjectNode();
        schema.put("type", "object");

        ObjectNode properties = schema.putObject("properties");

        // actions array FIRST
        ObjectNode actions = properties.putObject("actions");
        actions.put("type", "array");

        ObjectNode actionItem = actions.putObject("items");
        actionItem.put("type", "object");

        ObjectNode itemProperties = actionItem.putObject("properties");

        ObjectNode typeNode = itemProperties.putObject("type");
        typeNode.put("type", "string");
        ArrayNode enumNode = typeNode.putArray("enum");
        Arrays.stream(ActionRequest.ActionType.values()).forEach(t -> enumNode.add(t.name()));

        itemProperties.putObject("mark").put("type", "integer");
        itemProperties.putObject("offsetX").put("type", "number");
        itemProperties.putObject("offsetY").put("type", "number");
        itemProperties.putObject("text").put("type", "string");
        itemProperties.putObject("key").put("type", "string");

        ObjectNode keysNode = itemProperties.putObject("keys");
        keysNode.put("type", "array");
        keysNode.putObject("items").put("type", "string");

        itemProperties.putObject("app").put("type", "string");
        itemProperties.putObject("seconds").put("type", "number");
        itemProperties.putObject("amount").put("type", "integer");
        itemProperties.putObject("message").put("type", "string");
        itemProperties.putObject("risky").put("type", "boolean");

        ArrayNode requiredItem = actionItem.putArray("required");
        requiredItem.add("type");

        // reason string SECOND
        ObjectNode reason = properties.putObject("reason");
        reason.put("type", "string");
        reason.put("description", "short explanation of the actions, max 15 words");

        ArrayNode requiredRoot = schema.putArray("required");
        requiredRoot.add("actions");

        return schema;
    }

    public static String getSchemaAsText() {
        try {
            return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(buildSchema());
        } catch (Exception e) {
            return buildSchema().toString();
        }
    }
}
