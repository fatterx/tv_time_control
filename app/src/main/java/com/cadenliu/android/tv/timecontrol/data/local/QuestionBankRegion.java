// Copyright 2026 caden
// SPDX-License-Identifier: Apache-2.0

package com.cadenliu.android.tv.timecontrol.data.local;

import android.app.LocaleManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;

import androidx.annotation.RequiresApi;

import java.util.Locale;

public final class QuestionBankRegion {
    private static final String FALLBACK = "en-US";

    private QuestionBankRegion() {}

    public static String resolve(Context context) {
        if (Build.VERSION.SDK_INT >= 33) {
            LocaleManager manager = context.getSystemService(LocaleManager.class);
            if (manager != null) {
                return select(manager.getApplicationLocales(), manager.getSystemLocales());
            }
        }
        Configuration config = context.getResources().getConfiguration();
        if (Build.VERSION.SDK_INT >= 24) {
            return select(config.getLocales(), LocaleList.getEmptyLocaleList());
        }
        String bank = region(legacyLocale(config), Locale.ROOT, "");
        return bank == null ? FALLBACK : bank;
    }

    @RequiresApi(24)
    private static String select(LocaleList preferred, LocaleList system) {
        Locale systemLocale = system.isEmpty() ? Locale.ROOT : system.get(0);
        for (int i = 0; i < preferred.size(); i++) {
            Locale locale = preferred.get(i);
            String bank = region(locale, systemLocale, locale.getScript());
            if (bank != null) {
                return bank;
            }
        }
        for (int i = 0; i < system.size(); i++) {
            Locale locale = system.get(i);
            String bank = region(locale, Locale.ROOT, locale.getScript());
            if (bank != null) {
                return bank;
            }
        }
        return FALLBACK;
    }

    // Configuration.locale is the available API on Android 4.4 through 6.0.
    @SuppressWarnings("deprecation")
    private static Locale legacyLocale(Configuration config) {
        return config.locale == null ? Locale.ROOT : config.locale;
    }

    private static String region(Locale locale, Locale system, String script) {
        String language = locale.getLanguage();
        String country = locale.getCountry();
        if (country.isEmpty() && language.equals(system.getLanguage())) {
            country = system.getCountry();
        }
        return switch (language) {
            case "zh" -> chineseRegion(script, country);
            case "en" -> "GB".equals(country) ? "en-GB" : "en-US";
            case "ja" -> "ja-JP";
            case "ko" -> "ko-KR";
            case "th" -> "th-TH";
            case "in", "id" -> "id-ID";
            case "hi" -> "hi-IN";
            case "ms" -> "ms-MY";
            case "pt" -> "PT".equals(country) ? "pt-PT" : "pt-BR";
            case "es" -> country.isEmpty() || "ES".equals(country) ? "es-ES" : "es-MX";
            default -> null;
        };
    }

    private static String chineseRegion(String script, String country) {
        if ("Hans".equals(script)) {
            return "zh-CN";
        }
        if ("HK".equals(country) || "MO".equals(country)) {
            return "zh-HK";
        }
        return "Hant".equals(script) || "TW".equals(country) ? "zh-TW" : "zh-CN";
    }
}
