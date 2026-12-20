package com.hydroyura.eta.teacher.application.demo;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import java.util.List;

public final class DemoWordCatalog {

    private static final List<DemoWord> WORDS = List.of(
            new DemoWord("apple", List.of("яблоко"), PartOfSpeech.NOUN),
            new DemoWord("book", List.of("книга"), PartOfSpeech.NOUN),
            new DemoWord("house", List.of("дом"), PartOfSpeech.NOUN),
            new DemoWord("water", List.of("вода"), PartOfSpeech.NOUN),
            new DemoWord("friend", List.of("друг"), PartOfSpeech.NOUN),
            new DemoWord("time", List.of("время"), PartOfSpeech.NOUN),
            new DemoWord("city", List.of("город"), PartOfSpeech.NOUN),
            new DemoWord("day", List.of("день"), PartOfSpeech.NOUN),
            new DemoWord("table", List.of("стол"), PartOfSpeech.NOUN),
            new DemoWord("chair", List.of("стул"), PartOfSpeech.NOUN),
            new DemoWord("door", List.of("дверь"), PartOfSpeech.NOUN),
            new DemoWord("window", List.of("окно"), PartOfSpeech.NOUN),
            new DemoWord("car", List.of("машина"), PartOfSpeech.NOUN),
            new DemoWord("tree", List.of("дерево"), PartOfSpeech.NOUN),
            new DemoWord("school", List.of("школа"), PartOfSpeech.NOUN),
            new DemoWord("family", List.of("семья"), PartOfSpeech.NOUN),
            new DemoWord("money", List.of("деньги"), PartOfSpeech.NOUN),
            new DemoWord("morning", List.of("утро"), PartOfSpeech.NOUN),
            new DemoWord("night", List.of("ночь"), PartOfSpeech.NOUN),
            new DemoWord("world", List.of("мир"), PartOfSpeech.NOUN),

            new DemoWord("run", List.of("бежать"), PartOfSpeech.VERB),
            new DemoWord("read", List.of("читать"), PartOfSpeech.VERB),
            new DemoWord("write", List.of("писать"), PartOfSpeech.VERB),
            new DemoWord("speak", List.of("говорить"), PartOfSpeech.VERB),
            new DemoWord("go", List.of("идти"), PartOfSpeech.VERB),
            new DemoWord("see", List.of("видеть"), PartOfSpeech.VERB),
            new DemoWord("eat", List.of("есть"), PartOfSpeech.VERB),
            new DemoWord("drink", List.of("пить"), PartOfSpeech.VERB),
            new DemoWord("sleep", List.of("спать"), PartOfSpeech.VERB),
            new DemoWord("play", List.of("играть"), PartOfSpeech.VERB),
            new DemoWord("study", List.of("учиться"), PartOfSpeech.VERB),
            new DemoWord("help", List.of("помогать"), PartOfSpeech.VERB),
            new DemoWord("love", List.of("любить"), PartOfSpeech.VERB),
            new DemoWord("know", List.of("знать"), PartOfSpeech.VERB),
            new DemoWord("think", List.of("думать"), PartOfSpeech.VERB),

            new DemoWord("big", List.of("большой"), PartOfSpeech.ADJECTIVE),
            new DemoWord("small", List.of("маленький"), PartOfSpeech.ADJECTIVE),
            new DemoWord("good", List.of("хороший"), PartOfSpeech.ADJECTIVE),
            new DemoWord("new", List.of("новый"), PartOfSpeech.ADJECTIVE),
            new DemoWord("old", List.of("старый"), PartOfSpeech.ADJECTIVE),
            new DemoWord("long", List.of("длинный"), PartOfSpeech.ADJECTIVE),
            new DemoWord("happy", List.of("счастливый"), PartOfSpeech.ADJECTIVE),
            new DemoWord("sad", List.of("грустный"), PartOfSpeech.ADJECTIVE),
            new DemoWord("fast", List.of("быстрый"), PartOfSpeech.ADJECTIVE),
            new DemoWord("slow", List.of("медленный"), PartOfSpeech.ADJECTIVE),
            new DemoWord("hot", List.of("горячий"), PartOfSpeech.ADJECTIVE),
            new DemoWord("cold", List.of("холодный"), PartOfSpeech.ADJECTIVE),
            new DemoWord("young", List.of("молодой"), PartOfSpeech.ADJECTIVE),
            new DemoWord("beautiful", List.of("красивый"), PartOfSpeech.ADJECTIVE),
            new DemoWord("important", List.of("важный"), PartOfSpeech.ADJECTIVE)
    );

    private DemoWordCatalog() {
    }

    public static List<DemoWord> words() {
        return WORDS;
    }
}
