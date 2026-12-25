package com.hydroyura.eta.chatbot.view.util;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.CallbackData;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ViewUtils {

    /** Лимит Telegram на текст inline-кнопки (64 байта UTF-8). */
    public static final int TELEGRAM_BUTTON_LABEL_MAX_BYTES = 64;

    private static final int TELEGRAM_CALLBACK_DATA_MAX_BYTES = 64;

    private static final String ELLIPSIS = "…";

    /**
     * Собирает callback data из токенов и при превышении лимита Telegram (64 байта UTF-8)
     * логирует предупреждение. Проверка fail-soft: payload не усекается, исключение не бросается.
     */
    public static String createCallbackData(String... data) {
        var payload = CallbackData.of(data).raw();
        var length = utf8Length(payload);
        if (length > TELEGRAM_CALLBACK_DATA_MAX_BYTES) {
            log.warn("Callback payload too long ({} bytes): {}", length, payload);
        }
        return payload;
    }

    /**
     * Обрезает подпись inline-кнопки до 64 байт UTF-8 (лимит Telegram на текст кнопки),
     * не разрывая многобайтовые символы, и добавляет «…» при обрезке.
     */
    public static String truncateButtonLabel(String label) {
        return truncateToBytes(label, TELEGRAM_BUTTON_LABEL_MAX_BYTES);
    }

    /**
     * Обрезает строку до {@code maxBytes} байт UTF-8, не разрывая многобайтовые символы, и добавляет
     * «…» при обрезке; строка, которая уже укладывается в лимит, возвращается как есть. Нужна для
     * подписей, у которых бюджет делится между частями (например, кнопка слова в выборе слов: переводы
     * усекаются по остатку после резервирования маркера и суффикса POS/статуса).
     */
    public static String truncateToBytes(String value, int maxBytes) {
        if (value == null) {
            return "";
        }
        if (utf8Length(value) <= maxBytes) {
            return value;
        }

        var budget = maxBytes - ELLIPSIS.getBytes(StandardCharsets.UTF_8).length;
        if (budget <= 0) {
            return "";
        }
        var result = new StringBuilder();
        var used = 0;
        for (var i = 0; i < value.length();) {
            var codePoint = value.codePointAt(i);
            var symbol = new String(Character.toChars(codePoint));
            var symbolBytes = symbol.getBytes(StandardCharsets.UTF_8).length;
            if (used + symbolBytes > budget) {
                break;
            }
            result.append(symbol);
            used += symbolBytes;
            i += Character.charCount(codePoint);
        }
        return result.append(ELLIPSIS).toString();
    }

    /** Длина строки в байтах UTF-8 (лимиты Telegram на подписи кнопок считаются в байтах). */
    public static int utf8Length(String value) {
        return value == null ? 0 : value.getBytes(StandardCharsets.UTF_8).length;
    }

    public static int pageCount(int totalItems, int pageSize) {
        if (totalItems <= 0) {
            return 0;
        }
        var safePageSize = Math.max(1, pageSize);
        return (totalItems + safePageSize - 1) / safePageSize;
    }

    public static boolean hasPrev(int page) {
        return page > 0;
    }

    public static boolean hasNext(int page, int pageCount) {
        return page >= 0 && page + 1 < pageCount;
    }

    /**
     * Добавляет в конец клавиатуры ряд «⬅️/➡️» (callback-данные {@code <prefix>:prev|next}); ряд не
     * добавляется, если кнопок нет. Возвращает {@code void}, а не клавиатуру: {@code ScreenButtonHandlerGuardTest}
     * считает фабрикой экрана любой метод view-слоя с возвратом {@code List<List<InlineButton>>}.
     */
    public static void appendPaginationRow(List<List<ActionResult.InlineButton>> keyboard, int page,
            int totalPages, String callbackPrefix) {
        var navigation = new ArrayList<ActionResult.InlineButton>();
        if (hasPrev(page)) {
            navigation.add(new ActionResult.InlineButton(Buttons.PREV,
                    createCallbackData(callbackPrefix, Callbacks.PREV)));
        }
        if (hasNext(page, totalPages)) {
            navigation.add(new ActionResult.InlineButton(Buttons.NEXT,
                    createCallbackData(callbackPrefix, Callbacks.NEXT)));
        }
        if (!navigation.isEmpty()) {
            keyboard.add(navigation);
        }
    }

    /** «Страница N/M» (N 1-based) при {@code totalPages > 1}, иначе пустая строка. */
    public static String pageIndicator(int page, int totalPages) {
        return totalPages > 1 ? Messages.PAGE_INDICATOR.formatted(page + 1, totalPages) : "";
    }

    public static <T> List<T> pageSlice(List<T> items, int page, int pageSize) {
        var safePageSize = Math.max(1, pageSize);
        var safePage = Math.max(0, page);
        var from = safePage * safePageSize;
        if (from >= items.size()) {
            return List.of();
        }
        var to = Math.min(items.size(), from + safePageSize);
        return new ArrayList<>(items.subList(from, to));
    }
}
