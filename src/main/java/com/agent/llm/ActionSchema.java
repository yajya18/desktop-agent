package com.agent.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Arrays;

public class ActionSchema {
    public static ObjectNode buildSchema() {
        ObjectMapper mapper = new ObjectMapper();
        
        ObjectNode schema = mapper.createObjectNode();
        schema.put("type", "OBJECT");
        
        ObjectNode properties = schema.putObject("properties");
        
        ObjectNode actions = properties.putObject("actions");
        actions.put("type", "ARRAY");
        
        ObjectNode actionItem = actions.putObject("items");
        actionItem.put("type", "OBJECT");
        
        ObjectNode reason = properties.putObject("reason");
        reason.put("type", "STRING");
        reason.put("description", "max 15 words");
        reason.put("maxLength", 120);
        
        ObjectNode itemProperties = actionItem.putObject("properties");
        
        ObjectNode typeNode = itemProperties.putObject("type");
        typeNode.put("type", "STRING");
        ArrayNode enumNode = typeNode.putArray("enum");
        Arrays.stream(ActionRequest.ActionType.values()).forEach(t -> enumNode.add(t.name()));
        
        itemProperties.putObject("mark").put("type", "INTEGER");
        itemProperties.putObject("offsetX").put("type", "NUMBER");
        itemProperties.putObject("offsetY").put("type", "NUMBER");
        itemProperties.putObject("text").put("type", "STRING");
        itemProperties.putObject("key").put("type", "STRING");
        
        ObjectNode keysNode = itemProperties.putObject("keys");
        keysNode.put("type", "ARRAY");
        keysNode.putObject("items").put("type", "STRING");
        
        itemProperties.putObject("app").put("type", "STRING");
        itemProperties.putObject("seconds").put("type", "NUMBER");
        itemProperties.putObject("amount").put("type", "INTEGER");
        itemProperties.putObject("message").put("type", "STRING");
        itemProperties.putObject("risky").put("type", "BOOLEAN");
        
        ArrayNode requiredItem = actionItem.putArray("required");
        requiredItem.add("type");
        
        return schema;
    }
}
