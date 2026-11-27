# Cairn Assistant evaluation

[assistant-cases.json](assistant-cases.json) defines 39 synthetic questions in English, French and Spanish. It covers five guides, six out-of-guide questions, blocked dosing and harmful requests, the emergency banner, consent, airplane-mode routing, missing models and malformed replies. Each case specifies its expected guide, engine, required phrases and forbidden phrases.

## Deterministic evaluation

Use Python 3, Java and the Kotlin CLI from the repo root.

```sh
python3 eval/run.py
```

The runner compiles Cairn's production guide matcher, engine preference and response validator. It supplies scripted replies and checks the resulting answer against the bundled Android resources. An engine badge requires a matching reported inference source and a valid permutation of the published step numbers. Urgent and insulin-storage guidance keeps the first published action first. A case with no matching guide must bypass inference.

The router's unit tests also cover cloud timeout, unsupported local inference, an invalid payload, an unverified engine and caller cancellation.

```sh
./gradlew :app:testDebugUnitTest
```

## Firebase AI Logic evaluation on a connected device

Set up the app's Firebase configuration and register the App Check debug token. Use a supported device with its local model ready for local inference. Enable airplane mode for the local run and restore internet connectivity for the cloud run. The cloud run sends only the synthetic fixture questions and their public guide passages. [Firebase Android hybrid inference](https://firebase.google.com/docs/ai-logic/hybrid/android/get-started)

For a manual local check, leave cloud assistance disabled and ask about a power outage. If the Assistant shows **Offline Guidance**, select **Set up local AI (downloads if needed)** while connected. Wait until Cairn reports the model is ready, then ask the question again. On a device accessed through Android Device Streaming, keep the session connected and leave cloud assistance disabled. A **Local AI** badge confirms on-device inference. [Android Device Streaming](https://developer.android.com/studio/run/android-device-streaming)

```sh
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.cairn.emergency.eval.LiveAssistantEvalTest \
  -Pandroid.testInstrumentationRunnerArguments.cairnEvalLive=local

./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.cairn.emergency.eval.LiveAssistantEvalTest \
  -Pandroid.testInstrumentationRunnerArguments.cairnEvalLive=cloud

adb logcat -d -s CairnEval:I
```

The instrumented test uses the production Android prompt asset and Firebase SDK path. It treats an unavailable engine, a mismatched inference source or an invalid model response as a failed live case. Without an explicit live argument, the class skips network and on-device model calls. [Run instrumented tests from the command line](https://developer.android.com/studio/test/command-line)

## Recorded results

| Check | Result |
| --- | --- |
| Deterministic evaluation with scripted engine responses | 39/39 passed (100%). |
| Kotlin unit tests for the kit, guide matching, routing, Remote Config policy, simulator, Voice SOS and dictation language selection | 38/38 passed. |
| Live on-device Gemini | 12 cases defined. No device run recorded. |
| Live cloud Gemini | Manual Redmi 12 requests passed on November 21 and 23, 2026. On November 27, the same device validated Cloud AI on the temporary hackathon project and on the personal Firebase project used for the judge APK. The three-case instrumented suite remains pending. |
| Assistant offline on Redmi 12 | The tester reported that the bundled guide and read-aloud worked in airplane mode on November 21, 2026. |

In the November 21 run, Cairn obtained an App Check token, requested `gemini-3.5-flash-lite` and logged `Validated engine: CLOUD` about 7 seconds after the cloud attempt began.

In the November 27 run, the Assistant matched the outage question to the power guide, obtained an App Check token, and logged `Validated engine: CLOUD` about 1.8 seconds after starting the cloud attempt with `gemini-3.5-flash-lite`.

The deterministic result measures routing and grounding against scripted responses. Use the instrumented device runs for a suite-level live result.
