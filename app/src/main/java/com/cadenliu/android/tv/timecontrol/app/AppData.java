// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.app;

import android.content.Context;

import com.cadenliu.android.tv.timecontrol.data.local.AssetQuestionRepository;
import com.cadenliu.android.tv.timecontrol.data.local.PreferenceWatchRepository;
import com.cadenliu.android.tv.timecontrol.data.local.QuestionBankRegion;
import com.cadenliu.android.tv.timecontrol.domain.repository.WatchRepository;
import com.cadenliu.android.tv.timecontrol.domain.usecase.QuizUseCase;
import com.cadenliu.android.tv.timecontrol.platform.concurrent.AppWork;

public record AppData(WatchRepository store, QuizUseCase quizzes) {
    private static AppData loaded;
    private static String loadedRegion;

    public static void load(Context context, AppWork.Result<AppData> result) {
        Context application = context.getApplicationContext();
        AppWork.disk(() -> {
            String region = QuestionBankRegion.resolve(application);
            if (!region.equals(loadedRegion)) {
                WatchRepository store = loaded == null ? new PreferenceWatchRepository(application) : loaded.store();
                loaded = new AppData(store, new QuizUseCase(new AssetQuestionRepository(application, region)));
                loadedRegion = region;
            }
            return loaded;
        }, result);
    }
}
