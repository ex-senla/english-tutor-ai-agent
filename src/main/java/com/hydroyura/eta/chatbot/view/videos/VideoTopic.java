package com.hydroyura.eta.chatbot.view.videos;

import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.shared.api.Glyphs;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

/**
 * Каталог обучающих роликов (issue #113, design D6): ровно шесть тем в фиксированном порядке
 * (порядок {@code values()} — порядок кнопок меню роликов).
 *
 * <p>Идентификатор темы ({@link #id()}) стабилен и одновременно является ключом конфигурации
 * {@code eta.chatbot.videos.file-ids.<id>} и payload callback-кнопки {@code videos:<id>}. Подписи
 * кнопок и caption ролика — presentation-словарь ({@link com.hydroyura.eta.chatbot.view.Messages}).</p>
 */
public enum VideoTopic {

    REGISTRATION("registration", Glyphs.NOTE + " Регистрация учителя", Messages.VIDEO_CAPTION_REGISTRATION),

    STUDENT("student", Glyphs.ADD + " Добавление ученика", Messages.VIDEO_CAPTION_STUDENT),

    LESSON("lesson", Glyphs.DICTIONARY + " Урок и добавление слов", Messages.VIDEO_CAPTION_LESSON),

    EXERCISE("exercise", Glyphs.EXERCISE + " Генерация упражнения", Messages.VIDEO_CAPTION_EXERCISE),

    ACCOUNT("account", Glyphs.ACCOUNT + " Словарь и кабинет", Messages.VIDEO_CAPTION_ACCOUNT),

    SUPPORT("support", Glyphs.SUPPORT + " Поддержка и связь", Messages.VIDEO_CAPTION_SUPPORT);

    private final String id;

    private final String buttonLabel;

    private final String caption;

    VideoTopic(String id, String buttonLabel, String caption) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.buttonLabel = Objects.requireNonNull(buttonLabel, "buttonLabel must not be null");
        this.caption = Objects.requireNonNull(caption, "caption must not be null");
    }

    public String id() {
        return id;
    }

    public String buttonLabel() {
        return buttonLabel;
    }

    public String caption() {
        return caption;
    }

    public static Optional<VideoTopic> byId(String id) {
        return Arrays.stream(values())
                .filter(topic -> topic.id.equals(id))
                .findFirst();
    }
}
