package com.hydroyura.eta.exercise.infrastructure.persistence;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Locale;

/**
 * Преобразует {@link TopicKind} в нижний регистр при записи в колонку {@code topic_kind}
 * ({@code catalog}/{@code custom} — см. V7) и обратно без учёта регистра при чтении.
 */
@Converter
public class TopicKindConverter implements AttributeConverter<TopicKind, String> {

    @Override
    public String convertToDatabaseColumn(TopicKind attribute) {
        return attribute == null ? null : attribute.name().toLowerCase(Locale.ROOT);
    }

    @Override
    public TopicKind convertToEntityAttribute(String dbData) {
        return dbData == null ? null : TopicKind.valueOf(dbData.toUpperCase(Locale.ROOT));
    }
}
