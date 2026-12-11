package com.hydroyura.eta.dictionary.api.dictionary;

/**
 * Обновляет переводы и часть речи существующего слова (дубль по значению без учёта регистра).
 */
public interface UpdateWordInDictionary {

    void execute(UpdateWordCommand command);
}
