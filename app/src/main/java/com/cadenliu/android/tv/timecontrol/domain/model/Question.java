// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.domain.model;

import java.util.List;

public record Question(Subject subject, QuestionLevel level, String prompt, List<String> options, int correct) {}
