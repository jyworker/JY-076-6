package com.iyzipay.archive.desensitize;

import com.google.gson.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public class SensitiveDataDesensitizer {

    private final List<SensitiveFieldRule> rules;
    private final Masker masker;
    private final Map<String, SensitiveFieldRule> ruleCache;

    public SensitiveDataDesensitizer() {
        this(Masker.getDefaultRules());
    }

    public SensitiveDataDesensitizer(List<SensitiveFieldRule> rules) {
        this.rules = new ArrayList<SensitiveFieldRule>(rules);
        this.masker = new Masker();
        this.ruleCache = new ConcurrentHashMap<String, SensitiveFieldRule>();
    }

    public void addRule(SensitiveFieldRule rule) {
        if (rule != null) {
            this.rules.add(rule);
            this.ruleCache.clear();
        }
    }

    public void removeRule(String fieldName) {
        if (fieldName == null) {
            return;
        }
        for (int i = rules.size() - 1; i >= 0; i--) {
            if (fieldName.equalsIgnoreCase(rules.get(i).getFieldName())) {
                rules.remove(i);
            }
        }
        this.ruleCache.clear();
    }

    public String deserializeAndSanitize(String json) {
        if (json == null || json.isEmpty()) {
            return json;
        }
        try {
            JsonParser parser = new JsonParser();
            JsonElement element = parser.parse(json);
            sanitizeJsonElement(element);
            return new Gson().toJson(element);
        } catch (JsonSyntaxException e) {
            return sanitizePlainText(json);
        }
    }

    private void sanitizeJsonElement(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (element.isJsonObject()) {
            sanitizeJsonObject(element.getAsJsonObject());
        } else if (element.isJsonArray()) {
            sanitizeJsonArray(element.getAsJsonArray());
        }
    }

    private void sanitizeJsonObject(JsonObject obj) {
        Set<Map.Entry<String, JsonElement>> entries = obj.entrySet();
        for (Map.Entry<String, JsonElement> entry : entries) {
            String key = entry.getKey();
            JsonElement value = entry.getValue();
            SensitiveFieldRule rule = findRule(key);
            if (rule != null && value.isJsonPrimitive()) {
                JsonPrimitive primitive = value.getAsJsonPrimitive();
                if (primitive.isString()) {
                    String masked = masker.mask(primitive.getAsString(), rule);
                    obj.addProperty(key, masked);
                } else if (primitive.isNumber() && rule.getStrategy() != MaskStrategy.REMOVE) {
                    String numStr = primitive.getAsString();
                    String masked = masker.mask(numStr, rule);
                    if (masked != null && masked.matches("[0-9*\\-]+")) {
                        obj.addProperty(key, masked);
                    }
                }
            } else if (rule != null && rule.getStrategy() == MaskStrategy.REMOVE) {
                obj.remove(key);
            } else {
                sanitizeJsonElement(value);
            }
        }
    }

    private void sanitizeJsonArray(JsonArray array) {
        for (int i = 0; i < array.size(); i++) {
            sanitizeJsonElement(array.get(i));
        }
    }

    private SensitiveFieldRule findRule(String fieldName) {
        SensitiveFieldRule cached = ruleCache.get(fieldName);
        if (cached != null) {
            return cached;
        }
        for (SensitiveFieldRule rule : rules) {
            if (rule.matches(fieldName)) {
                ruleCache.put(fieldName, rule);
                return rule;
            }
        }
        return null;
    }

    private String sanitizePlainText(String text) {
        String result = text;
        for (SensitiveFieldRule rule : rules) {
            if (rule.getFieldName() != null && result.contains(rule.getFieldName())) {
                result = result.replaceAll("(?i)" + Pattern.quote(rule.getFieldName()),
                        masker.mask(rule.getFieldName(), rule));
            }
        }
        return result;
    }
}
