package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hydroyura.eta.chatbot.infrastructure.persistence.ChatContextJson;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Чтение персистентного состояния в обход JPA-кэшей (JDBC) — доказательство того, что
 * чат и данные реально попали в PostgreSQL.
 */
public final class BotDbInspector {

    private final JdbcTemplate jdbcTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public BotDbInspector(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public String chatState(Long chatId) {
        return jdbcTemplate.queryForObject("SELECT state FROM chat WHERE chat_id = ?", String.class, chatId);
    }

    /**
     * Мягкое чтение состояния чата: {@code null}, если строки {@code chat} ещё нет (апдейт не
     * дошёл до создания чата). Аддитивно к строгому {@link #chatState(Long)} (issue #151, design D9).
     */
    public String chatStateOrNull(Long chatId) {
        return jdbcTemplate.query("SELECT state FROM chat WHERE chat_id = ?",
                (rs, rowNum) -> rs.getString(1), chatId).stream().findFirst().orElse(null);
    }

    public Map<String, Object> chatContext(Long chatId) {
        var json = contextJson(chatId);
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse chat context JSON", e);
        }
    }

    /**
     * Возвращает {@code chat.context} в типизированном (декодированном) виде через
     * {@link ChatContextJson}: целые числа — как {@code Integer}, списки — как {@code List}
     * и т.д. В отличие от {@link #chatContext(Long)}, не возвращает сырую обёртку
     * {@code {"t": "int", "v": 1}}.
     */
    public Map<String, Object> chatContextDecoded(Long chatId) {
        return new ChatContextJson().read(contextJson(chatId));
    }

    private String contextJson(Long chatId) {
        return jdbcTemplate.queryForObject("SELECT context::text FROM chat WHERE chat_id = ?", String.class, chatId);
    }

    public List<Map<String, Object>> rows(String table) {
        return jdbcTemplate.queryForList("SELECT * FROM " + table);
    }

    public int count(String table) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }
}
