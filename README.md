# BunkBuddy

BunkBuddy is a native Android attendance companion (Java).

## Current build: 0.9.1
- Add subjects with attended and held class counts.
- Record each class as attended or missed.
- View per-subject attendance, progress bars, and an overall average.
- See combined totals for subjects, attended classes, and missed classes.
- Search subjects by name and sort them from lowest attendance upward.
- Set a separate required attendance percentage for each subject.
- See safe-skip estimates based on each subject's own requirement.
- View on-track, at-risk, or below-requirement status labels.
- Undo the most recent attendance entry when it was recorded by mistake.
- Edit subject names and class totals, or delete a subject.
- Review recent attendance activity.
- Export subject totals and attendance history as a CSV-formatted report through Android's share menu.
- Calculate whether missing one additional class would keep a subject at or above a chosen attendance threshold.
- Subject data and history are saved locally on the device using SharedPreferences. Excel files are read on-device and are not uploaded to a server.

## Run
Open this repository in Android Studio, allow Gradle sync, select an Android device, and press Run.

## Current limitations
- Excel timetable upload supports .xlsx files, worksheet selection, detected degree/semester/section selection, a class-period preview, subject import, and a saved weekly timetable view. Parsing currently targets timetable grids with day labels in column C, section labels in column D, and period cells in E/F/G/H/J/K; other university layouts may need an adapter.
- No account registration, email verification, or cloud sync yet.
- The skip calculator is deterministic arithmetic, not the AI risk model.
- Undo is available only for the latest history action and the subject must still exist.
- CSV export shares report text through Android's share menu; choose an app that can save or receive CSV/text.
- The AI model in \`ai_model/\` is a separate training project and is not yet integrated into the Android app.

## Technology
- Java native Android app
- Android Gradle Plugin 8.6.1
- Gradle 8.7
- compileSdk 35, minSdk 23


## Authentication preview: 0.9.1
- Added local on-device demo email/password sign-up and login screens.
- Added password visibility controls and a Google sign-in entry point.
- Google authentication and email verification are not active until Firebase/Google OAuth is configured.
- Demo credentials are stored locally; do not use a real password. This is not production authentication.


## Firebase preparation: 0.9.1
- Prepared Firebase Authentication dependencies and Google Services Gradle plugin version declaration.
- Add the Firebase project's `google-services.json` to `app/` and then apply the Google Services plugin before building.
- Email/password and Google authentication are not connected until the Firebase app configuration and provider settings are completed.
