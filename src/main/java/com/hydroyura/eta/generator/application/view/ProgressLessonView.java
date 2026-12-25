package com.hydroyura.eta.generator.application.view;

import java.util.List;
import lombok.Value;

@Value
public class ProgressLessonView {

    String date;

    long durationMinutes;

    int wordCount;

    List<ProgressWordView> words;
}
