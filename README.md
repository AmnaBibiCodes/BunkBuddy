# BunkBuddy

BunkBuddy is a native Android attendance companion (Java).

## Current build: 0.3.0
- Add subjects with attended and held class counts.
- Record each class as attended or missed.
- View per-subject attendance and an overall average.
- See the estimated number of additional classes you can miss while staying at the default 75% threshold.
- Edit subject names and class totals, or delete a subject.
- Review recent attendance activity.
- Calculate whether missing one additional class would keep a subject at or above a chosen attendance threshold.
- Subject data and history are saved locally on the device using SharedPreferences.

## Run
Open this repository in Android Studio, allow Gradle sync, select an Android device, and press Run.

## Current limitations
- Timetable Excel import is not implemented yet.
- No account registration, email verification, or cloud sync yet.
- The skip calculator is deterministic arithmetic, not the AI risk model.
- The AI model in \`ai_model/\` is a separate training project and is not yet integrated into the Android app.

## Technology
- Java native Android app
- Android Gradle Plugin 8.6.1
- Gradle 8.7
- compileSdk 35, minSdk 23
