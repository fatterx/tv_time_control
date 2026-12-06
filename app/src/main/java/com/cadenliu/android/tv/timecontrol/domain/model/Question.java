package com.cadenliu.android.tv.timecontrol.domain.model;

import java.util.List;

public record Question(Subject subject, QuestionLevel level, String prompt, List<String> options, int correct) {}
