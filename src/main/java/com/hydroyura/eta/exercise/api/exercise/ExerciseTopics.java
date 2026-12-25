package com.hydroyura.eta.exercise.api.exercise;

import java.util.List;
import java.util.Optional;

/**
 * Read-порт каталога грамматических тем для других модулей (chatbot).
 *
 * <p>Деревья, дочерние узлы, поиск и проверки существования отдают только <em>видимые</em> узлы:
 * лист видим при {@code published ∧ enabled}, раздел — если в его поддереве есть видимый лист.
 * Поиск возвращает только листья. {@link #path} и {@link #displayTopic} строятся по <em>полному</em>
 * каталогу, включая заготовки, чтобы упражнения по снятым с публикации темам отображались
 * названием, а не идентификатором.</p>
 */
public interface ExerciseTopics {

    List<TopicView> roots();

    List<TopicView> children(String slug);

    List<TopicView> search(String query);

    boolean exists(String slug);

    Optional<TopicView> find(String slug);

    Optional<TopicView> parent(String slug);

    /** Путь «Корень › Подраздел › Тема» по полному каталогу; пустая строка для неизвестного slug. */
    String path(String slug);

    /**
     * Строит отображаемое имя по типизированной теме: путь каталога (для не-листа — с пометкой
     * «раздел» и перечнем видимых подтем) для {@link CatalogTopic}, канонический текст для
     * {@link CustomTopic}, пустая строка для {@link NoTopic}.
     */
    String displayTopic(ExerciseTopic topic);
}
