package com.hydroyura.eta.exercise.application.port;

import java.util.List;

public record WordData(String value, List<String> translations, String partOfSpeech) {
}
