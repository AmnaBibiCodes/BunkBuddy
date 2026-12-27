# BunkBuddy

BunkBuddy is a native Android attendance-management application built with **Java and Android Studio**. It helps students organize their class attendance, import a weekly timetable, understand attendance requirements, estimate safe skips, and view an AI-assisted attendance-risk prediction.

> **Project status:** Completed student project / demonstration build  
> **Application ID:** `com.bunkbuddy.app`  
> **Version:** `0.9.1` (versionCode 10)  
> **Default branch:** `main`

---

## Contents

- [Overview](#overview)
- [Main features](#main-features)
- [Technology stack](#technology-stack)
- [Dependencies](#dependencies)
- [How attendance calculations work](#how-attendance-calculations-work)
- [How timetable import works](#how-timetable-import-works)
- [Credit-hour calculation](#credit-hour-calculation)
- [AI attendance-risk model](#ai-attendance-risk-model)
- [Authentication and account features](#authentication-and-account-features)
- [Notifications](#notifications)
- [Project structure](#project-structure)
- [Build and run](#build-and-run)
- [Git and GitHub workflow](#git-and-github-workflow)
- [Important configuration and privacy notes](#important-configuration-and-privacy-notes)
- [Known implementation notes](#known-implementation-notes)

## Overview

The purpose of BunkBuddy is to make attendance easier to track and understand. Students can work with their own subjects and timetable instead of maintaining separate manual calculations. The app combines deterministic attendance mathematics with a separate TensorFlow Lite model for AI-based risk estimation.

The skip calculator and the AI risk model are **not the same feature**:

- The skip calculator applies attendance formulas and the student's required attendance threshold.
- The AI component runs a trained machine-learning model packaged as a TensorFlow Lite `.tflite` asset.

## Main features

- Native Android application written in Java.
- Student sign-in/account flow backed by Firebase Authentication configuration.
- Home dashboard and subject-based attendance tracking.
- Record attendance for individual class meetings.
- Attendance percentages and progress indicators.
- Subject-level attendance requirement and safe-skip calculation.
- Weekly timetable import from an Excel `.xlsx` file.
- Timetable parsing, preview, and subject/period organization.
- Credit-aware handling of theory and laboratory periods.
- Attendance history and reporting/export functionality.
- AI-assisted attendance-risk prediction using TensorFlow Lite.
- Class reminder/notification components.
- Material Components interface, RecyclerView-based lists, and dark-mode UI support.

Feature availability can depend on the user's configuration, Android version, permissions, and Firebase project setup.

## Technology stack

| Area | Technology |
|---|---|
| Language | Java |
| IDE | Android Studio |
| Android build plugin | Android Gradle Plugin 8.6.1 |
| Gradle wrapper | 8.7 |
| Android compile SDK | 35 |
| Android target SDK | 35 |
| Android minimum SDK | 24 |
| UI components | Material Components, RecyclerView |
| Authentication | Firebase Authentication; Google sign-in flow uses Android Credential Manager libraries |
| On-device ML inference | TensorFlow Lite 2.17.0 |
| ML training workflow | Python / TensorFlow-Keras workflow in Google Colab (training notebook and exact hyperparameters should be consulted for reproducibility) |
| Timetable input | Excel `.xlsx` file selected on-device |
| Local app data | Android local persistence (implementation-specific storage) |

## Dependencies

The following are the dependencies declared in `app/build.gradle`:

| Dependency | Version | Purpose |
|---|---:|---|
| `com.google.android.material:material` | 1.13.0 | Material UI components and styling |
| `androidx.recyclerview:recyclerview` | 1.4.0 | Efficient scrolling lists for subjects/history |
| `com.google.firebase:firebase-bom` | 35.3.0 | Aligns compatible Firebase library versions |
| `com.google.firebase:firebase-auth` | Firebase BoM-managed | Firebase user authentication |
| `org.tensorflow:tensorflow-lite` | 2.17.0 | Loads and runs the trained model on-device |
| `androidx.credentials:credentials` | 1.3.0 | Android Credential Manager API |
| `androidx.credentials:credentials-play-services-auth` | 1.3.0 | Credential Manager integration with Google Play services |
| `com.google.android.libraries.identity.googleid:googleid` | 1.1.1 | Google identity credential support |

Build plugins declared at the project level:

- `com.android.application` — 8.6.1
- `com.google.gms.google-services` — 4.6.0

The Gradle project uses Google, Maven Central, and the Gradle Plugin Portal repositories as configured in `settings.gradle`.

## How attendance calculations work

For a subject, the basic attendance percentage is:

```
Attendance % = (Attended classes / Held classes) × 100
```

For example, if a student attended 17 out of 20 held classes:

```
(17 / 20) × 100 = 85%
```

The app compares the calculated percentage with the minimum attendance requirement configured for that subject. The threshold is subject-specific; it should not be assumed to be identical for every course.

### Safe-skip calculation

The skip calculation asks: **if the student misses one more class, will the resulting attendance remain at or above the required percentage?**

Let:
- A = attended class units
- H = total held class units
- R = required attendance fraction (for example, 0.85 for 85%)

After missing one additional equivalent class unit:

```
Projected attendance = A / (H + 1) × 100
```

A skip is within the configured threshold only when:

```
A / (H + 1) >= R
```

This is a mathematical projection, not a guarantee about university policy. The app's result depends on accurate attendance records and the unit convention used by the relevant subject.

## How timetable import works

1. The student selects an Excel `.xlsx` timetable file through Android's file picker.
2. The app reads the workbook on the device.
3. The timetable parser identifies the relevant worksheet and timetable information.
4. The user selects or confirms degree/program, semester, and section where those choices are detected.
5. The app interprets the timetable grid and maps scheduled cells to weekdays, periods, and subjects.
6. A preview is presented so the student can review the detected periods before importing.
7. The confirmed timetable is used to organize the weekly schedule and support attendance-related features.

The current parser was developed around the timetable layout used during the project. Its known layout assumptions include day labels in column C, section labels in column D, and timetable period cells in columns E/F/G/H/J/K. A different university's workbook may require parser adjustments. Empty cells, merged cells, alternate headers, and different period layouts can affect extraction.

The workbook is processed locally by the app; the timetable file is not intentionally uploaded to a remote server as part of the import workflow.

## Credit-hour calculation

Credit hours provide a way to compare courses whose weekly timetable contains different types of meetings. A theory class and a laboratory session may have different period lengths or institutional credit weights.

The project uses the following working rule for attendance aggregation:

- One theory period is treated as one attendance credit unit.
- Three laboratory periods are treated as one attendance credit hour/unit for credit-aware summaries.

This is a project calculation convention and should be checked against the university's official course-credit policy. It does not mean that every university awards laboratory credit in exactly this ratio.

**Why it matters:** without a credit-aware approach, a course with several lab periods could dominate a combined attendance summary simply because it has more timetable periods. Credit weighting helps summaries reflect the intended course-credit contribution. Per-class history and per-subject percentages should still be interpreted using the app's own recorded units.

## AI attendance-risk model

BunkBuddy includes a TensorFlow Lite model file:

```
app/src/main/assets/bunkbuddy_attendance_risk.tflite
```

The Android application uses TensorFlow Lite to load the model from its assets and perform local inference. The model is separate from the deterministic safe-skip formula.

### Training and deployment workflow

The development workflow discussed for this project was:

1. Prepare a labelled attendance-risk dataset in a Python notebook environment (Google Colab).
2. Clean and prepare the data and its input features.
3. Train a TensorFlow/Keras model on the prepared data.
4. Evaluate the trained model before deployment.
5. Save the trained Keras model (the `.keras` model artifact).
6. Convert the trained model to TensorFlow Lite format using TensorFlow Lite conversion tools.
7. Place the resulting `.tflite` file in the Android app's `app/src/main/assets/` directory.
8. Add the TensorFlow Lite runtime dependency to the Android app.
9. Load the asset with the TensorFlow Lite Interpreter and provide input values in the exact order, shape, and data type expected by the model.
10. Read the model output and map it to the app's risk presentation.

### Important model reproducibility note

The repository's Android build file confirms the TensorFlow Lite runtime dependency and the model asset path. However, the exact training notebook, dataset source, feature names/order, preprocessing/scaling values, model layer architecture, optimizer, loss function, epochs, batch size, train/test split, evaluation metrics, and output-class mapping must be taken from the original Colab training notebook and Android inference code. They are deliberately not guessed in this README. Keep those artifacts together with the project if you need to reproduce or scientifically validate the model.

The model's prediction is an estimate based on its training data. It is not an official university decision and should not replace the student's own attendance records or academic regulations.

## Authentication and account features

The project declares Firebase Authentication and Google Credential Manager-related dependencies. The Google Services Gradle plugin is also configured in the root build file.

For a working Firebase setup:
- Create or use the Firebase project associated with the Android application.
- Register the Android app with application ID `com.bunkbuddy.app`.
- Place the matching `google-services.json` file in the `app/` module directory.
- Enable the authentication providers used by the app in Firebase Console.
- Keep signing fingerprints and OAuth configuration consistent with the build being tested.

Never commit private service credentials, signing keys, passwords, or other secrets to a public repository. If a credential has ever been committed, rotate it; deleting it from the latest file is not sufficient.

## Notifications

The Android manifest declares:
- `INTERNET`
- `POST_NOTIFICATIONS`
- `RECEIVE_BOOT_COMPLETED`

It also registers the app's `ClassReminderReceiver` for the app reminder action and boot-completed broadcast. Notification behavior depends on runtime permission, Android notification settings, and the scheduling/receiver implementation.

## Project structure

Important paths in the repository include:

```
BunkBuddy/
├── app/
│   ├── build.gradle
│   └── src/
│       └── main/
│           ├── AndroidManifest.xml
│           └── assets/
│               └── bunkbuddy_attendance_risk.tflite
├── build.gradle
├── settings.gradle
├── gradle/
│   └── wrapper/
└── README.md
```

The Java source and resource folders live under `app/src/main/` (including the package `com.bunkbuddy.app`). This outline shows key files and is not an exhaustive listing of every screen, drawable, layout, or Java class.

## Build and run

### Requirements

- Android Studio compatible with Android Gradle Plugin 8.6.1.
- JDK 17 or a compatible configured Gradle JDK (the development machine used for the final build used Temurin JDK 21).
- Android SDK Platform 35.
- Android SDK Build Tools installed by Android Studio.
- An emulator or Android device with USB debugging enabled for device testing.

### Steps

1. Clone the repository:

```bash
git clone https://github.com/AmnaBibiCodes/BunkBuddy.git
cd BunkBuddy
```

2. Open the project folder in Android Studio.
3. Allow Gradle to sync and download dependencies.
4. Confirm the correct SDK and JDK are configured.
5. Connect an Android device or start an emulator.
6. Press **Run** in Android Studio.

### Build a debug APK from the Windows PowerShell terminal

From the project root:

```powershell
.\gradlew.bat :app:assembleDebug
```

The APK is normally generated at:

```
app/build/outputs/apk/debug/app-debug.apk
```

## Git and GitHub workflow

The project was maintained in a local Windows directory and synchronized with GitHub.

### Clone (first-time setup)

```powershell
cd D:\Projects
git clone https://github.com/AmnaBibiCodes/BunkBuddy.git
cd BunkBuddy
```

### Pull the latest GitHub changes

Run this before starting work when the remote repository may contain newer commits:

```powershell
git pull origin main
```

### Check changed files

```powershell
git status
```

### Stage changes

Stage all intended project changes:

```powershell
git add .
```

Or stage one file:

```powershell
git add README.md
```

### Commit changes locally

```powershell
git commit -m "Describe the change"
```

### Push commits to GitHub

```powershell
git push origin main
```

### Typical daily sequence

```powershell
git pull origin main
# Make and test changes
git status
git add .
git commit -m "Update attendance features"
git push origin main
```

**Meaning of the commands:**
- `git clone` downloads the repository and creates a local working copy.
- `git pull origin main` brings remote `main` changes into the current local branch.
- `git status` shows modified, staged, and untracked files.
- `git add` stages changes for the next commit.
- `git commit` saves a local snapshot in Git history.
- `git push origin main` sends local commits to GitHub's `main` branch.

If Git reports a merge conflict, inspect the conflicted files, resolve the markers, test the project, stage the resolved files, commit, and push. Do not use force-push as a routine fix.

## Important configuration and privacy notes

- Do not publish `google-services.json` if it contains configuration you intend to keep private; follow Firebase's current security guidance and restrict API keys appropriately.
- Never commit passwords, access tokens, signing keystores, private keys, or real student records.
- Keep the original ML training notebook and dataset documentation separate from the deployed model when they contain sensitive or licensed data.
- The app's predictions depend on the quality and representativeness of the training data.
- Timetable parsing depends on workbook layout and should be tested with each new institution's format.

## Known implementation notes

- Android configuration in the repository: compileSdk 35, targetSdk 35, minSdk 24, versionCode 10, versionName 0.9.1.
- The root build file declares Android Gradle Plugin 8.6.1 and Google Services plugin 4.6.0.
- The app module declares Material Components 1.13.0, RecyclerView 1.4.0, Firebase BoM 35.3.0, TensorFlow Lite 2.17.0, Credential Manager 1.3.0, and Google ID 1.1.1.
- The app includes the TensorFlow Lite model asset at `app/src/main/assets/bunkbuddy_attendance_risk.tflite`.
- Exact ML training hyperparameters and feature preprocessing should be documented from the original notebook and inference implementation rather than inferred from the model filename.

---

## Project repository

[AmnaBibiCodes/BunkBuddy](https://github.com/AmnaBibiCodes/BunkBuddy)
