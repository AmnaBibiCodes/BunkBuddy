# BunkBuddy

BunkBuddy is a native Android attendance companion for university students.

## Android Studio starter (v0.1.0)
- Native Java Android app.
- Dashboard starter screen.
- Working one-class "Can I skip?" attendance calculation.
- Gradle 8.7 / Android Gradle Plugin 8.6.1 / JDK 17.

## Run
1. Clone or download this repository.
2. Open the repository root in Android Studio.
3. Install Android SDK Platform 35 if prompted and allow Gradle sync.
4. Connect an Android phone with USB debugging and press Run.

The first Gradle sync downloads Gradle and Android Gradle Plugin, so internet is required. Keep the project and Gradle cache on D: if C: space is limited.

## Current limitations
Login, email verification, Excel timetable import, saved attendance history, and the trained AI predictor are not implemented in this first milestone. The attendance check is a deterministic calculation, not AI.

The existing `ai_model/` folder contains the separate model-training starter. It is not yet connected to the Android app.
