# Watch Break

[简体中文](README.md) | English

A parental screen-time and quiz control app for Android TVs and set-top boxes running Android 4.4 (API 19) and above. Parents choose which TV apps to track, set the watch time per round, and configure the quiz scope. When time is up, the app tries to pause playback and shows a full-screen multiple-choice quiz. Completing the quiz or entering the parental PIN starts the next viewing round.

## Screenshots

| Home Dashboard | Parental Settings |
| :---: | :---: |
| ![Home Dashboard](assets/screenshots/home.png) | ![Parental Settings](assets/screenshots/settings.png) |
| **Parental PIN** | **Full-Screen Quiz** |
| ![Parental PIN](assets/screenshots/pin.png) | ![Full-Screen Quiz](assets/screenshots/quiz.png) |

## Installation and Setup

The current application ID is `com.cadenliu.android.tv.timecontrol`.

1. Install the APK on your TV, then open **Watch Break** from the TV app list.
2. Select **Enable accessibility** and turn on **Watch Break** in system settings. If the shortcut fails, the app displays setup guidance; you can also open **Can’t find accessibility?** from the home screen. Newer TVs may require enabling **Allow restricted settings** in the app info page first. Android 4.4 and 5.0 use a system overlay window for the full-screen quiz; if your device provides a "Display over other apps" toggle, allow **Watch Break**.
3. Open **Parental settings**, create a 4-digit PIN, go to **Select apps**, check the apps you want to time, and choose **Save selected apps**.
4. Configure the watch duration and quiz mode, then select **Save settings**. Parents can choose by grade (Grades 1–6) and subjects, or select **Add & subtract to 20 (10)**. The default duration is 10 minutes per round, with options for 1, 5, 10, 15, 20, 30, 45, or 60 minutes.
5. Choose **Open a viewing app** from the home screen, or launch a selected app directly from the TV home screen. Navigate with the remote's D-pad and press Select/OK. Use **Try a question** to preview the quiz screen.

Both the UI and question banks support Simplified Chinese, Traditional Chinese, English, Japanese, Korean, Thai, Indonesian, Hindi, Malay, Portuguese, and Spanish. By default the app follows the TV system language and falls back to English for unsupported languages. On Android 13 and above, you can also set a per-app language if your TV provides an App Languages menu.

## Xiaomi TVs Without an Accessibility Settings Entry

Some Xiaomi TV firmwares do not expose the standard Accessibility settings screen. After installing the APK, enable and authorize ADB debugging on the TV, then connect from your computer:

```bash
adb connect <TV_IP>:5555
bash tools/enable-accessibility.sh <TV_IP>:5555
```

The script only updates the specified device and preserves already-enabled services (such as XiaoAi). Return to **Watch Break** afterward: seeing **Waiting for app selection** or **Waiting for a viewing app** on the home screen confirms that the monitoring service is connected.

## Auto-Resume After Reboot

Open the app first and enable the **Watch Break** accessibility service. After the TV reboots, the app receives `BOOT_COMPLETED` and prepares the question bank and settings for the authorized service. Android automatically reconnects the accessibility service and restores any saved viewing progress or pending quiz without needing to reopen the app manually. If your TV firmware clears accessibility grants across reboots, re-enable the service and verify the status on the home screen.

## Timing and Question Banks

- Watch time accumulates only while a selected app is in the foreground. Returning to the launcher, switching to another app, or turning the screen off pauses the timer. Time continues to count while browsing or pausing inside a selected app as long as it remains in the foreground.
- **By grade** mode requires 1 correct answer per round by default. **Add & subtract to 20** requires 10 correct answers per round, with operands and answers within integers `0`–`20`. In both modes, each wrong answer adds 1 to the remaining count, and each correct answer draws a new question if more remain. The active question and remaining count are saved locally and survive reboots.
- Parents can select any elementary grade from Grade 1 to Grade 6 and enable any combination of **Math**, **English**, and **Language arts**. Each regional bank contains 200 multiple-choice questions per grade and subject (54,000 questions across 15 regional banks). English lessons keep English practice content with localized instructions; Math exercises use local vocabulary, currencies, and decimal formatting. Curriculum pacing varies by school.
- Question banks are chosen by the app's active language and region (or the TV's system locale if no per-app language is set). Supported regions are Mainland China, Taiwan (China), Hong Kong (China), the United States, the United Kingdom, Japan, South Korea, Thailand, Indonesia, India, Malaysia, Brazil, Portugal, Spain, and Mexico. Macau (China) shares the Hong Kong (China) bank; other Spanish locales use the Mexico bank; other English and Portuguese locales fall back to the US and Brazil banks respectively; Traditional Chinese without a matching region uses the Taiwan (China) bank.
- When switching language or region, subsequent new questions are drawn from the updated regional bank while keeping the current on-screen question, options, and remaining count intact. Question banks and settings are stored locally on the TV.
- When upgrading from older versions, previous multi-grade ranges map to the lower grade in the range (for example, Grades 3–4 maps to Grade 3), and any in-progress question remains answerable.
- When time is up, the app first tries to click a visible pause button inside the selected app's UI. If none is found, it dispatches a media pause key event and requests media audio focus while the quiz is open to help compatible players pause audio and video. Some third-party players may continue playing; playback can be resumed after unlocking.
- Timing and full-screen quiz enforcement depend on the Android Accessibility Service. Disabling the service, uninstalling the app, or switching to a standalone HDMI input affects enforcement. System settings and app management remain under the device's control.

## Source Structure

The project uses a single Gradle module. Java sources are under `app/src/main/java/com/cadenliu/android/tv/timecontrol/`:

| Directory | Responsibility |
| --- | --- |
| `domain/model`, `domain/usecase` | Pure Java rules for timing, question selection, and quiz progress |
| `domain/repository` | Repository interfaces for question banks, parental settings, and watch progress |
| `data/local` | Regional offline TSV question banks and `SharedPreferences` persistence |
| `presentation/home`, `presentation/shared` | Home dashboard, parental settings, and shared quiz / PIN UI |
| `platform/accessibility`, `platform/boot`, `platform/concurrent` | Accessibility monitoring, playback pause, boot receiver, and background work |
| `app` | Dependency wiring for repositories and use cases |

`MainActivity` and `WatchService` in the root package keep their original Android component names so in-place upgrades preserve launcher shortcuts and existing accessibility grants.

## Building Locally

Requires JDK 17, Android SDK Platform 35, and Android SDK Build-Tools 35.0.0. From the project root, run:

```bash
./gradlew :app:assembleDebug :app:lintDebug
```

Use `gradlew.bat` on Windows. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Regional question banks live in `app/src/main/assets/questions/` and are named by language and region tag (for example, `zh-TW.tsv` and `es-MX.tsv`). The Mainland China bank (`zh-CN.tsv`) preserves the original questions. Templates, vocabularies, and regional overrides for the other banks live in `tools/question-data/`. After editing them, run `python3 tools/generate-questions.py` to regenerate the TSVs, and run with `--check` to verify output integrity, counts, prompts, and options.

Grade progression draws on public curriculum references such as England's primary mathematics programme of study, Japan's elementary arithmetic curriculum guide, and Brazil's BNCC; all exercises were written specifically for this project. [England Mathematics Curriculum](https://www.gov.uk/government/publications/national-curriculum-in-england-mathematics-programmes-of-study/national-curriculum-in-england-mathematics-programmes-of-study) · [Japan MEXT Elementary Math Guide](https://www.mext.go.jp/content/20211102-mxt_kyoiku02-100002607_04.pdf) · [Brazil BNCC](https://basenacionalcomum.mec.gov.br/images/BNCC_EI_EF_110518_versaofinal_site.pdf)

## License

This project is licensed under the [Apache License 2.0](LICENSE).
