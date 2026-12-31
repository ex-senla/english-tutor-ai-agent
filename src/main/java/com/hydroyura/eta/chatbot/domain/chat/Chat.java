package com.hydroyura.eta.chatbot.domain.chat;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Агрегат чата: состояние и типизированный контекст по enum-ключам {@link ContextKey}.
 *
 * <p>Публичного доступа к внутренней карте нет: чтение/запись только через типизированные
 * аксессоры. Шов персистентности — {@link #contextView()} / {@link #restoreContext(Map)}.</p>
 */
@Slf4j
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class Chat {

    @Getter
    private final ChatId id;

    @Getter
    private ChatState state;

    private final EnumMap<ContextKey, Object> context = new EnumMap<>(ContextKey.class);

    public static Chat ofDefaults(ChatId id) {
        var chat = new Chat(id);
        chat.updateState(ChatState.INITIAL);
        return chat;
    }

    public void updateState(ChatState chatState) {
        if (state == ChatState.AWAITING_STUDENT_DELETE && chatState != state) {
            remove(ContextKey.STUDENT_DELETE_CONFIRMATION);
        }
        this.state = chatState;
    }

    public String beginStudentDelete(int messageId) {
        var token = UUID.randomUUID().toString();
        var studentId = get(ContextKey.SELECTED_STUDENT_ID, String.class);
        putStringList(ContextKey.STUDENT_DELETE_CONFIRMATION, List.of(studentId, Integer.toString(messageId), token));
        updateState(ChatState.AWAITING_STUDENT_DELETE);
        return token;
    }

    public boolean isCurrentStudentDelete(int messageId, String token) {
        return state == ChatState.AWAITING_STUDENT_DELETE && messageId > 0
                && Integer.valueOf(messageId).equals(context.get(ContextKey.ACTIVE_INLINE_MENU_ID))
                && context.get(ContextKey.SELECTED_STUDENT_ID) instanceof String studentId
                && isCanonicalUuid(studentId) && isCanonicalUuid(token)
                && List.of(studentId, Integer.toString(messageId), token)
                        .equals(context.get(ContextKey.STUDENT_DELETE_CONFIRMATION));
    }

    private static boolean isCanonicalUuid(String value) {
        if (value == null || value.length() != 36) {
            return false;
        }
        try {
            return UUID.fromString(value).toString().equals(value);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /**
     * Возвращает значение по ключу с проверкой типа; {@code null}, если ключ отсутствует.
     */
    public <T> T get(ContextKey key, Class<T> type) {
        Objects.requireNonNull(key, "key must not be null");
        Objects.requireNonNull(type, "type must not be null");
        var value = context.get(key);
        if (value == null) {
            return null;
        }
        if (!type.isInstance(value)) {
            throw typeMismatch(key, type, value);
        }
        return type.cast(value);
    }

    /**
     * Возвращает значение по ключу или {@code fallback}, если ключ отсутствует.
     * При наличии ключа с несовпадающим типом бросает исключение (fail-fast, fallback не возвращается).
     */
    public <T> T getOrDefault(ContextKey key, Class<T> type, T fallback) {
        var value = get(key, type);
        return value == null ? fallback : value;
    }

    /**
     * Записывает значение по ключу, проверяя соответствие верхнему типу {@link ContextKey#getValueType()}.
     */
    public void put(ContextKey key, Object value) {
        Objects.requireNonNull(key, "key must not be null");
        Objects.requireNonNull(value, "value must not be null");
        if (!key.getValueType().isInstance(value)) {
            throw new IllegalStateException("Chat context key " + key + " expects " + key.getValueType().getName()
                    + " but got " + value.getClass().getName());
        }
        context.put(key, value);
    }

    /**
     * Записывает список строк для ключа, объявленного как {@code List}.
     */
    public void putStringList(ContextKey key, List<String> value) {
        Objects.requireNonNull(key, "key must not be null");
        Objects.requireNonNull(value, "value must not be null");
        requireCollectionKind(key, List.class);
        context.put(key, value);
    }

    /**
     * Записывает множество строк для ключа, объявленного как {@code Set}.
     */
    public void putStringSet(ContextKey key, Set<String> value) {
        Objects.requireNonNull(key, "key must not be null");
        Objects.requireNonNull(value, "value must not be null");
        requireCollectionKind(key, Set.class);
        context.put(key, value);
    }

    /**
     * Возвращает {@code List<String>} по ключу со значением-списком; {@code null} при отсутствии ключа.
     */
    public List<String> getStringList(ContextKey key) {
        Objects.requireNonNull(key, "key must not be null");
        var value = context.get(key);
        if (value == null) {
            return null;
        }
        if (!(value instanceof List<?>)) {
            throw typeMismatch(key, List.class, value);
        }
        return castToStringList((List<?>) value);
    }

    /**
     * Возвращает {@code Set<String>} по ключу со значением-множеством; {@code null} при отсутствии ключа.
     */
    public Set<String> getStringSet(ContextKey key) {
        Objects.requireNonNull(key, "key must not be null");
        var value = context.get(key);
        if (value == null) {
            return null;
        }
        if (!(value instanceof Set<?>)) {
            throw typeMismatch(key, Set.class, value);
        }
        return castToStringSet((Set<?>) value);
    }

    public void remove(ContextKey key) {
        Objects.requireNonNull(key, "key must not be null");
        context.remove(key);
    }

    public void removeAll(Collection<ContextKey> keys) {
        Objects.requireNonNull(keys, "keys must not be null");
        keys.forEach(this::remove);
    }

    public void clear() {
        context.clear();
    }

    /**
     * Неизменяемый снапшот контекста со строковыми ключами для персистентности.
     */
    public Map<String, Object> contextView() {
        var view = new LinkedHashMap<String, Object>();
        context.forEach((key, value) -> view.put(key.getValue(), value));
        return Collections.unmodifiableMap(view);
    }

    /**
     * Восстанавливает контекст из прочитанных значений; неизвестный строковый ключ — WARN и пропуск.
     */
    public void restoreContext(Map<String, Object> raw) {
        Objects.requireNonNull(raw, "raw must not be null");
        raw.forEach((stringKey, value) -> {
            var key = ContextKey.fromValue(stringKey);
            if (key.isEmpty()) {
                log.warn("Unknown chat context key '{}', skipping", stringKey);
                return;
            }
            if (value == null) {
                return;
            }
            // Храним как есть: повреждённый/устаревший тип выявляется fail-fast при типизированном чтении.
            context.put(key.get(), value);
        });
    }

    private static IllegalStateException typeMismatch(ContextKey key, Class<?> expected, Object value) {
        return new IllegalStateException("Chat context key " + key + " expects " + expected.getName()
                + " but found " + value.getClass().getName());
    }

    private static void requireCollectionKind(ContextKey key, Class<?> collectionType) {
        if (!collectionType.isAssignableFrom(key.getValueType())) {
            throw new IllegalStateException("Chat context key " + key + " is declared as " + key.getValueType()
                    .getName()
                    + ", not a " + collectionType.getSimpleName());
        }
    }

    // Единственные инкапсулированные unchecked-касты: элементы коллекций гарантированно строки
    // на всех путях записи (putStringList/putStringSet и ChatContextJson.readList/readSet).
    @SuppressWarnings("unchecked")
    private static List<String> castToStringList(List<?> list) {
        return (List<String>) list;
    }

    @SuppressWarnings("unchecked")
    private static Set<String> castToStringSet(Set<?> set) {
        return (Set<String>) set;
    }
}
