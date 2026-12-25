package com.hydroyura.eta.chatbot.application.config.properties;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Конфигурация обучающих роликов (issue #113, design D10): Telegram {@code file_id} ролика по
 * идентификатору темы {@code eta.chatbot.videos.file-ids.<topic-id>}.
 *
 * <p>Пустое или отсутствующее значение допустимо: старт приложения не падает, а тема отвечает
 * fail-soft «Ролик временно недоступен» (design D4). Видеофайлы в репозитории не хранятся;
 * замена ролика — правкой конфигурации без правок кода.</p>
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "eta.chatbot.videos")
public class ChatbotVideoProperties {

    private Map<String, String> fileIds = new LinkedHashMap<>();

    /**
     * {@code file_id} темы ролика или {@code null}, если значение не задано/пустое. Значение
     * нормализуется {@code trim}; ключ, отсутствующий в конфигурации, — тоже {@code null}.
     */
    public String fileId(String topicId) {
        if (Objects.isNull(topicId)) {
            return null;
        }
        var value = fileIds.get(topicId);
        if (StringUtils.isBlank(value)) {
            return null;
        }
        return value.trim();
    }
}
