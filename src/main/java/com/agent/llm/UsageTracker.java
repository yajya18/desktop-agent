package com.agent.llm;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

public class UsageTracker {

    private static final String ZONE = "America/Los_Angeles";
    private static final File USAGE_FILE = new File(System.getenv("APPDATA") + "\\DesktopAgent\\usage.json");
    private final ObjectMapper mapper = new ObjectMapper();

    private String currentDateStr;
    private Map<String, Integer> modelCounts;
    private Map<String, Boolean> exhaustedModels;

    public UsageTracker() {
        load();
    }

    private synchronized void load() {
        String today = LocalDate.now(ZoneId.of(ZONE)).toString();
        exhaustedModels = new HashMap<>();
        
        if (USAGE_FILE.exists()) {
            try {
                Map<String, Object> data = mapper.readValue(USAGE_FILE, new TypeReference<Map<String, Object>>() {});
                String fileDate = (String) data.get("date");
                if (today.equals(fileDate)) {
                    modelCounts = (Map<String, Integer>) data.get("counts");
                    if (modelCounts == null) modelCounts = new HashMap<>();
                    
                    Map<String, Boolean> ex = (Map<String, Boolean>) data.get("exhausted");
                    if (ex != null) exhaustedModels = ex;
                } else {
                    modelCounts = new HashMap<>();
                }
            } catch (Exception e) {
                modelCounts = new HashMap<>();
            }
        } else {
            modelCounts = new HashMap<>();
        }
        currentDateStr = today;
    }

    private synchronized void save() {
        try {
            USAGE_FILE.getParentFile().mkdirs();
            Map<String, Object> data = new HashMap<>();
            data.put("date", currentDateStr);
            data.put("counts", modelCounts);
            data.put("exhausted", exhaustedModels);
            mapper.writeValue(USAGE_FILE, data);
        } catch (IOException e) {
            System.err.println("Warning: failed to save usage tracking data.");
        }
    }

    public synchronized void recordCall(String model) {
        String today = LocalDate.now(ZoneId.of(ZONE)).toString();
        if (!today.equals(currentDateStr)) {
            currentDateStr = today;
            modelCounts.clear();
            exhaustedModels.clear();
        }
        modelCounts.put(model, modelCounts.getOrDefault(model, 0) + 1);
        save();
    }

    public synchronized int callsToday(String model) {
        String today = LocalDate.now(ZoneId.of(ZONE)).toString();
        if (!today.equals(currentDateStr)) {
            return 0;
        }
        return modelCounts.getOrDefault(model, 0);
    }
    
    public synchronized void markExhausted(String model) {
        exhaustedModels.put(model, true);
        save();
    }
    
    public synchronized boolean isExhausted(String model) {
        String today = LocalDate.now(ZoneId.of(ZONE)).toString();
        if (!today.equals(currentDateStr)) {
            return false;
        }
        return exhaustedModels.getOrDefault(model, false);
    }
}
