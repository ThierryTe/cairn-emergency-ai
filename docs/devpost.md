# Devpost submission draft

## Tagline

Emergency copilot, on-device first.

## Inspiration

A household can lose power and connectivity during the same emergency. Advice that was easy to find online may become inaccessible just as decisions get harder. Cairn is designed for households that need a practical offline plan, including people caring for children, pets, or family members with accessibility or medical needs.

## What it does

Cairn is an Android preparedness app with a household profile, a personalized 72-hour kit, sourced emergency guidance, and two offline practice scenarios. In Voice SOS, a user can describe a situation, review a Rescue Card and editable message, and confirm before opening the phone or messaging app. English, French and Spanish are available, with read-aloud and dictation where Android speech services support them.

## How we used Firebase AI Logic

Cairn's Kotlin router calls Firebase AI Logic at runtime. On a compatible device it checks whether Gemini Nano can run locally. It uses Gemini 3.5 Flash-Lite for eligible connected questions after the user enables cloud assistance. For guide answers, the model orders published passages by relevance. Cairn validates the returned passage IDs and displays the approved source text with the actual engine badge. Local Gemini can also propose household profile fields for review. App Check supplies app attestation, and Remote Config controls the cloud flag, request timeout, and bundled prompt version.

## What we learned

Preparedness benefits from giving AI a small, testable role. The kit uses fixed rules for quantities. The Assistant can put relevant passages first while the offline guides remain independently available. For emergency communication, the user reviews the facts and decides when to open the Android communication interface.

## What was built during the submission period

The Android MVP, household-to-kit flow, guide-based Assistant, simulator, Voice SOS workflow and accessibility controls were developed for this entry. The project uses Android Studio starter scaffolding and the team's visual mockup. OpenAI Codex assisted with code, tests, documentation and localization drafts. OpenAI ImageGen created the simulator card artwork.

## Before submitting

- Record and verify on-device Gemini Nano 4 and cloud inference in the app. Run the device checks for Voice SOS and accessibility.
- Review Firebase client key restrictions and prepare public Git history without the earlier Firebase configuration or device identifiers. Verify that GitHub detects Apache 2.0 in the public repository’s About section, then add the repo URL to the submission.
- Upload the final video to YouTube as **Public** and add its URL to the submission. Keep it at or under three minutes with English narration or subtitles.
- Confirm submission by **November 30, 2026 at 2:00 p.m. PST (22:00 UTC)**. [Official rules](https://firebasehybridaihackathon.devpost.com/rules)
