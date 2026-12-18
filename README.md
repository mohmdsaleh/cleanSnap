# CleanSnap — Smart Media Organizer & Cleaner (Android / Kotlin / Jetpack Compose)

A production-ready Android Studio project built with **Kotlin**, **Jetpack Compose (Material 3)**, **MVVM**, **MediaStore Scoped Storage (Android 11+)**, **Media3 ExoPlayer**, **Room**, **Coil**, and **Google ML Kit (On-Device)**.

## Key Features
1. **Mode 1 — Quick Review (Single View):**
   - Full-screen preview with prominent **Keep** and **Delete** buttons plus smooth **Swipe Left / Swipe Right** gestures and **Undo**.
   - **Auto-play muted** videos via Media3 ExoPlayer with one-tap Mute/Unmute toggle and progress bar.
   - Stages marked items and commits them to Android's **System Trash** in a single OS confirmation dialog.
2. **Mode 2 — Customizable Grid View & Drag-to-Select:**
   - Responsive `LazyVerticalGrid` with dynamic **column slider (2–6)** and **Pinch-to-Zoom**.
   - **Quick-Tap Mark** mode for rapid single-tap selection without opening files.
   - **Drag-to-Select:** Long-press and drag continuously across thumbnails to select/mark batches smoothly.
3. **On-Demand AI Categorization (Google ML Kit):**
   - Runs strictly **on-demand** on any chosen folder/album OR any custom batch selected in Grid View (`AI Split`).
   - Categorizes into **People & Faces**, **Documents & Text**, **Buildings & Architecture**, **Nature & Outdoors**, **Food & Drink**, **Vehicles & Transport**, and **Other**.
   - Uses `320x320` downscaled thumbnails + 4 parallel coroutine workers + Room DB caching (~25–60 seconds for 1,000 photos on modern phones, instant on repeat views).
   - Includes an optional on-demand **Blur & Similar Photos** tab (Laplacian variance + 64-bit dHash).
4. **Heavy Files First (Filter & Sort by Size):**
   - Sort by **Largest First**, **Smallest First**, **Newest**, or **Oldest**.
   - Quick filter chips: `> 5 MB`, `> 10 MB`, `> 50 MB`, `> 100 MB`, plus `Photos` / `Videos`.
5. **Android System Trash Bin (Safe Delete):**
   - Uses `MediaStore.createTrashRequest` (Android 11+ / API 30+) so deleted files stay recoverable for 30 days in System Trash.
   - Restore or permanently delete (`MediaStore.createDeleteRequest`) directly from the Trash tab.
6. **Zip & Share:**
   - Select multiple photos/videos from any view, compress into a `.zip` archive in app cache, and share via Android's native Share Sheet (`FileProvider`).
7. **Dark & Light Mode:**
   - Full Material 3 Light, Dark, and System theme support persisted via DataStore Preferences.

---

## Push to GitHub & Automatic APK Build (GitHub Actions)

This repository includes `.github/workflows/build-apk.yml`, which automatically compiles the Android project using **JDK 17**, **Android SDK**, and **Gradle 8.9** and uploads the ready-to-install `app-debug.apk` as a build artifact.

### 1. Push to a new GitHub repository
```bash
cd CleanSnap
git init
git add .
git commit -m "Initial commit: CleanSnap Android app"
git branch -M main
git remote add origin https://github.com/<YOUR_USERNAME>/<YOUR_REPO>.git
git push -u origin main
```

### 2. Download the built APK from GitHub
1. Open your repository on GitHub and click the **Actions** tab.
2. Open the latest **Build Android APK** workflow run.
3. Scroll down to **Artifacts** and download **CleanSnap-Debug-APK**.
4. You can also trigger a manual build anytime via **Actions → Build Android APK → Run workflow**, or push a version tag (`git tag v1.0.0 && git push origin v1.0.0`) to automatically create a GitHub Release with the APK attached.

---

## Opening Locally in Android Studio
1. Extract `CleanSnap_Android_Project.zip`.
2. Open the `CleanSnap` folder in **Android Studio Ladybug (2024.2)** or newer.
3. Wait for Gradle Sync to finish and run on an **Android 11 (API 30)+** device or emulator.
