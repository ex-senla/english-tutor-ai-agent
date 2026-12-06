package com.hydroyura.eta.chatbot.domain.action;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Типизированное значение callback-данных Telegram-кнопки.
 *
 * <p>Wire-формат — {@code prefix:part[:part…]}. Разбор происходит ровно один раз в
 * {@code UpdateParser}; потребители стейт-машины получают части payload только через этот тип
 * и не выполняют собственный разбор строки.</p>
 *
 * <p>Индексация частей (относительно полного списка {@link #parts()}):</p>
 * <ul>
 * <li>{@code parts[0]} — префикс (цель первичного диспатча);</li>
 * <li>{@code parts[1..]} — упорядоченные части payload.</li>
 * </ul>
 *
 * <p>Конвенция индексации {@link #arg(int)} (payload-части):</p>
 * <table>
 * <tr><th>вызов</th><th>значение</th><th>пример для {@code adm:back:menu}</th></tr>
 * <tr><td>{@code arg(0)}</td><td>первая payload-часть (= {@link #subAction()})</td><td>{@code "back"}</td></tr>
 * <tr><td>{@code arg(1)}</td><td>вторая payload-часть</td><td>{@code "menu"}</td></tr>
 * <tr><td>{@code arg(i)}</td><td>(i+1)-я payload-часть</td><td>—</td></tr>
 * </table>
 * Поведение вне диапазона: {@code arg(i)} при {@code i < 0} или отсутствии части возвращает
 * {@code null} (не бросает исключение).
 *
 * <p>Разделитель — двоеточие, поэтому двоеточие внутри позиционного токена недопустимо.
 * «Хвостовые» потребители (например, slug темы), которым нужен весь остаток payload без потерь,
 * обязаны использовать {@link #payload()}, который реконструирует payload из частей.</p>
 */
public record CallbackData(String prefix, List<String> parts) {

    public CallbackData {
        Objects.requireNonNull(prefix, "prefix must not be null");
        parts = List.copyOf(parts);
    }

    /**
     * Единственная точка разбора сырой callback-строки: полный сплит по {@code ":"}.
     *
     * @param raw сырая строка callback data (не {@code null})
     * @return типизированное значение; data без двоеточия даёт только префикс и пустой payload
     */
    public static CallbackData parse(String raw) {
        Objects.requireNonNull(raw, "raw must not be null");
        var parts = List.copyOf(Arrays.asList(raw.split(":", -1)));
        return new CallbackData(parts.get(0), parts);
    }

    /**
     * Собирает значение из последовательности токенов (симметрично {@link #raw()}).
     * Используется слоем view для сериализации wire-формата.
     */
    public static CallbackData of(String... tokens) {
        Objects.requireNonNull(tokens, "tokens must not be null");
        if (tokens.length == 0) {
            return new CallbackData("", List.of(""));
        }
        var parts = List.copyOf(Arrays.asList(tokens));
        return new CallbackData(parts.get(0), parts);
    }

    /**
     * Первая payload-часть (под-действие), если она есть. Пусто, когда data без {@code ":"}.
     */
    public Optional<String> subAction() {
        return parts.size() > 1 ? Optional.of(parts.get(1)) : Optional.empty();
    }

    /**
     * Payload-часть по индексу; {@code arg(0)} эквивалентен {@link #subAction()}.
     *
     * @return часть payload или {@code null} при выходе за диапазон
     */
    public String arg(int i) {
        if (i < 0) {
            return null;
        }
        var index = i + 1;
        if (index >= parts.size()) {
            return null;
        }
        return parts.get(index);
    }

    /**
     * Полный payload — всё после первого двоеточия, реконструируется из частей без потерь.
     */
    public String payload() {
        if (parts.size() <= 1) {
            return "";
        }
        return String.join(":", parts.subList(1, parts.size()));
    }

    /**
     * Сериализация обратно в wire-формат {@code prefix:part[:part…]}.
     */
    public String raw() {
        return String.join(":", parts);
    }
}
