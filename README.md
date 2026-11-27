# Cairn

**Emergency copilot, on-device first.**

Cairn helps households prepare for emergencies and find essential guidance when connectivity drops. The Android app turns a household profile into a 72-hour checklist, offers source-grounded emergency guidance, and lets someone prepare a Rescue Card or an editable message when typing is difficult. The checklist, offline guides, simulator, and essential SOS tools work without AI.

## What you can do

- Review, edit and save a household profile. It can include children, pets, medical needs and accessibility needs.
- Prepare a personalized 72-hour kit. Quantities follow deterministic rules and readiness reflects the items you check.
- Ask about the topics in the bundled guides. The Assistant shows its sources and the engine used for each validated AI response.
- Practice flood and power-outage decisions in two offline scenarios.
- Use Voice SOS to prepare and review a Rescue Card, attach a fresh device location, and open the phone keypad or an editable SMS after confirmation.
- Use English, French or Spanish. Dictation and read-aloud depend on the Android speech services and voices installed for the selected language.

## Build and run

Use Android Studio with the Android 17 SDK platform (`platforms;android-37.0`), Build Tools 36.1.0, and a JDK 25 available to Gradle. The APK supports Android API 26 and up. For the Gemini Nano 4 demo, a Pixel 10 is a recommended test device. Use the Redmi 12 for the cloud and offline fallback paths. Confirm model availability on the device before recording. [Firebase Android hybrid setup](https://firebase.google.com/docs/ai-logic/hybrid/android/get-started) · [Supported devices by Gemini Nano version](https://developers.google.com/ml-kit/genai/#device_support)

1. Create or open a Firebase project. Register the Android package `com.cairn.emergency`, then enable Firebase AI Logic with the Gemini Developer API in the console. [Firebase AI Logic setup](https://firebase.google.com/docs/ai-logic/get-started)
2. Download the registered app's `google-services.json` and save it as `app/google-services.json`. The root [example](google-services.json.example) shows the file shape. CI uses that example for compilation and unit tests.
3. Build and run the debug app on Android Studio. For a command-line build from the repo root, use:

   ```sh
   ./gradlew :app:assembleDebug :app:testDebugUnitTest
   ```

4. Use **Cloud options** in the Assistant to opt in, then ask about a power outage while connected. Find the token in Android Studio Logcat under `DebugAppCheckProvider` and register it in **Firebase Console → App Check → Apps → Manage debug tokens** for this Android app. Keep the token private. Retry the request after registration. [App Check debug provider](https://firebase.google.com/docs/app-check/android/debug-provider)
5. Confirm valid App Check requests in the Firebase console and enable enforcement for **Firebase AI Logic** for the submission project. The debug build uses the registered debug token. For a signed release, link the Firebase project to Play Integrity, register the release signing certificate's SHA-256 in App Check, and choose the verdict requirements for your distribution channel. [App Check for Firebase AI Logic](https://firebase.google.com/docs/ai-logic/app-check) · [Play Integrity setup](https://firebase.google.com/docs/app-check/android/play-integrity-provider)

Keep the real Firebase configuration, App Check debug tokens and signing keys out of Git. Review the credentials and earlier repository history before publishing.

### Switch Firebase projects

When a temporary hackathon project expires, register `com.cairn.emergency` in the replacement Firebase project and enable Firebase AI Logic with the Gemini Developer API. Replace `app/google-services.json` with the file for that Android app, then rebuild and install with the same application ID and signing key to retain the local profile, kit, and preferences.

Register the debug token shown by the installed build for the Android app in the replacement project's App Check console. Enable App Check enforcement for Firebase AI Logic there. Publish Remote Config overrides in the replacement project if you need them. Cairn ships with defaults for all routing settings.

To verify the switch, open **Cairn Assistant** while connected, choose **Cloud options → Allow for this session**, and ask **“What should I do during a power outage?”** A **Cloud AI** badge and the debug log `Validated engine: CLOUD` confirm the call. **Offline Guidance** means Cairn is showing the bundled guide. Keep debug tokens private when sharing logs. [Firebase AI Logic setup](https://firebase.google.com/docs/ai-logic/get-started) · [App Check debug provider](https://firebase.google.com/docs/app-check/android/debug-provider)

## How Firebase AI Logic is used

The SDK call is `generateContent()` in [AiRouter.kt](app/src/main/java/com/cairn/emergency/ai/AiRouter.kt). [AssistantRanking.kt](app/src/main/java/com/cairn/emergency/feature/assistant/AssistantRanking.kt) passes the selected public guide passages and the user's question to the router. Cairn accepts only a complete permutation of the passage IDs and displays the shipped guide text. The household editor uses the local model to propose fields and asks the user to review them before saving. [HouseholdViewModel.kt](app/src/main/java/com/cairn/emergency/feature/household/HouseholdViewModel.kt)

| Request | Result |
| --- | --- |
| Guide question with cloud off, no network, or a safety-sensitive topic | Try local inference after checking device availability. Display the sourced guide whenever inference is unavailable. |
| Eligible question with cloud consent, validated internet and the cloud feature enabled | Try Gemini 3.5 Flash-Lite in the cloud. Failed, timed-out or invalid results can fall back to local inference, then to the bundled guide. |
| Question outside the guide topics | Show the scope message and the emergency shortcut when applicable. |
| Household extraction | Try local Gemini. The manual editor stays available. |

[CairnApplication.kt](app/src/main/java/com/cairn/emergency/CairnApplication.kt) installs App Check before loading [Remote Config](app/src/main/java/com/cairn/emergency/ai/AiRemoteConfig.kt). You can set the following parameters in Firebase Remote Config and publish the template. Shipped defaults work before the first fetch and are used for unsupported values.

| Parameter | Type | Shipped default | Accepted values |
| --- | --- | --- | --- |
| `assistant_cloud_enabled` | Boolean | `true` | `true` or `false`. Cloud still requires consent. |
| `assistant_timeout_ms` | Number | `8000` | Local attempt timeout, from `5000` to `12000` ms. |
| `assistant_cloud_timeout_ms` | Number | `20000` | Cloud attempt timeout, from `10000` to `25000` ms. |
| `assistant_prompt_version` | String | `v1` | `v1` or `v2`, both bundled in the APK. |
| `household_prompt_version` | String | `v1` | `v1`, the bundled household prompt. |

## Evaluation and safety

[Evaluation results and live-test commands](eval/README.md) · [Device acceptance for Voice SOS](docs/voice-sos.md) · [Guide sources and artwork](SOURCES.md)

Household and kit data stay in local storage. With cloud consent, an eligible Assistant question and its guide passages may leave the device. Android dictation can use the device's speech service, which may need connectivity. Voice SOS starts with on-device dictation and asks before using the phone's alternative speech service. Cairn does not collect analytics. The app opens communication interfaces after confirmation. Emergency calls and message delivery depend on Android and the carrier.

Cairn provides general preparedness information. Follow local authorities during an emergency and contact emergency services if anyone is in immediate danger. Review the safety-critical translations independently before a public release.

## What was built during the submission period

Cairn's Android MVP in this repository includes the household profile, personalized kit, grounded Assistant, simulator, localized accessibility, expanded SOS and Voice SOS, and the evaluation harness. The project uses the Android Studio starter scaffolding, standard platform and Firebase libraries, and the team's supplied visual mockup.

OpenAI Codex assisted with implementation, tests, documentation and localization drafts. OpenAI ImageGen created the two simulator banners. The guide text consists of original summaries of the public sources listed in [SOURCES.md](SOURCES.md).

## Roadmap

Expand the reviewed guide library and device coverage. Photo requests, adaptive simulations and nearby Bluetooth SOS are future features.

Explore offline QR sharing for a household emergency plan. Household members could exchange a meeting point and a short list of actions without a network or account, with a preview before sharing.

Licensed under the [Apache License, Version 2.0](LICENSE).
