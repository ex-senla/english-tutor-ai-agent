package com.hydroyura.eta.exercise.application.type;

import java.util.ArrayList;
import java.util.List;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Общий разбор JSON-ответа LLM в {@link CandidateItem}. Схема — надмножество схем типов:
 * {@code {"items":[{"sentence":"…","options":[…],"answer":"…"}]}}; какие поля обязательны — решает
 * контракт типа. Неизвестные ключи игнорируются (как и раньше при разборе через Spring AI).
 */
final class CandidateItemParser {

    private static final char BOM = '\uFEFF';

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private CandidateItemParser() {
    }

    static List<CandidateItem> parse(String completionText) {
        var root = readRoot(extractJsonObject(completionText));
        if (!root.isObject()) {
            throw new LlmResponseFormatException("Response root must be a JSON object");
        }
        var itemsNode = root.get("items");
        if (itemsNode == null || !itemsNode.isArray()) {
            throw new LlmResponseFormatException("Response must contain an \"items\" array");
        }
        var items = new ArrayList<CandidateItem>();
        for (var element : itemsNode) {
            if (!element.isObject()) {
                throw new LlmResponseFormatException("Every element of \"items\" must be a JSON object");
            }
            items.add(new CandidateItem(text(element, "sentence"), options(element), text(element, "answer")));
        }
        return items;
    }

    private static String extractJsonObject(String completionText) {
        if (completionText == null) {
            throw new LlmResponseFormatException("Response is empty");
        }
        var text = completionText.replace(String.valueOf(BOM), "").strip();
        var start = text.indexOf('{');
        var end = text.lastIndexOf('}');
        if (start < 0 || end < start) {
            throw new LlmResponseFormatException("Response contains no JSON object");
        }
        return text.substring(start, end + 1);
    }

    private static JsonNode readRoot(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (JacksonException e) {
            throw new LlmResponseFormatException("Response is not valid JSON", e);
        }
    }

    private static String text(JsonNode item, String field) {
        var node = item.get(field);
        if (node == null || node.isNull()) {
            return "";
        }
        if (!node.isString()) {
            throw new LlmResponseFormatException("Field \"" + field + "\" must be a string");
        }
        return node.asString();
    }

    private static List<String> options(JsonNode item) {
        var node = item.get("options");
        if (node == null || node.isNull()) {
            return List.of();
        }
        if (!node.isArray()) {
            throw new LlmResponseFormatException("Field \"options\" must be an array of strings");
        }
        var options = new ArrayList<String>();
        for (var option : node) {
            if (!option.isString()) {
                throw new LlmResponseFormatException("Field \"options\" must be an array of strings");
            }
            options.add(option.asString());
        }
        return options;
    }
}
