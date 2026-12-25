package com.hydroyura.eta.generator.application.view;

import lombok.Value;

@Value
public class ProgressDynamicsView {

    long totalWords;

    long addedInPeriod;

    long learnedInPeriod;

    long currentTotal;

    long currentNew;

    long currentInProgress;

    long currentLearned;

    long atStartTotal;

    long atStartNew;

    long atStartInProgress;

    long atStartLearned;
}
