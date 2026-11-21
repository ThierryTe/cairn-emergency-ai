# Cairn architecture

Cairn is a single Android app using Jetpack Compose and Material 3. Feature view models own household, kit, assistant and simulator state. The SOS workflow keeps the current message and incident fields in the active UI. A saved household remains available to the Rescue Card as a separate set of suggested facts.

## Local features

- Room stores the household, the kit checks and simulator decisions. Database migrations preserve the household and checklist rows.
- DataStore stores accessibility preferences. Android per-app language APIs set the locale on supported versions, and older versions use the app's local language preference.
- The kit view model combines the saved profile and the deterministic kit rules. Checking an item changes readiness. Quantities remain independent from AI.
- Localized Android resources contain the offline emergency guides and deterministic simulator steps. The simulator saves choices and pending feedback so a session can resume.
- Android SpeechRecognizer accepts editable dictation. Android TextToSpeech uses an installed offline voice for the selected language. Voice SOS uses local command matching, a reviewed editable draft, and confirmed system intents. A location fix is optional and expires after two minutes.

## Firebase startup and inference

`CairnApplication.onCreate` initializes Firebase, installs the build variant's App Check provider, then initializes Remote Config. Debug uses the debug provider. Release uses Play Integrity. Firebase console registration and enforcement complete the configuration.

`AiRemoteConfig` starts from the shipped policy, uses activated values from the Firebase cache, and fetches updates asynchronously. The timeout is bounded, and prompt selection only accepts versions packaged with the APK. A server-side cloud switch can disable cloud routing. User consent, validated internet and the safety policy must also allow it.

`AiRouter` is the Firebase model boundary. It uses `ONLY_ON_DEVICE` after a runtime availability check and `ONLY_IN_CLOUD` for an eligible cloud attempt. The app manages the fallback to preserve the user's routing and safety choices. Only a matching SDK-reported inference source can earn an engine badge.

The Assistant looks up a bundled topic and immediately shows curated passages. Gemini ranks the passages using an approved bundled prompt. Cairn accepts a complete ordering of the existing IDs and preserves the first step of safety-sensitive guidance. The app reconstructs the answer from its resources. Questions outside the guides bypass the model. Household extraction uses only the local model, a validated profile draft and human review.

For cloud attempts, the router first obtains the current App Check token through Firebase. Debug logs distinguish waiting for that token from waiting for Gemini. The AI router logs attempted and validated engine names. Logs contain no prompts or household data. The [evaluation suite](../eval/README.md) covers deterministic policy, grounding, timeouts and refusal behavior. Connected-device tests exercise the production prompt and Firebase path.
