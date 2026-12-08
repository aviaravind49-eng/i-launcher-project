# iLauncher – iOS-style Android launcher (source project)

## Build the APK without Android Studio (easiest, ~5 min, free)
1. Create a free GitHub account and a new repository.
2. Upload everything in this folder (including the hidden `.github` folder) to the repository.
3. Open the repo's **Actions** tab > **Build APK** > it runs automatically (or press **Run workflow**).
4. When it turns green, open the run and download the **iLauncher-apk** artifact (a zip containing `app-debug.apk`).
5. Copy the APK to your phone, install it, press Home > choose "iLauncher" > Always.

## Build the APK with Android Studio
1. Install Android Studio (Koala or newer). Open this folder (`ILauncher`).
2. Let Gradle sync (needs internet once; it downloads Gradle 8.7, AGP 8.5.2, Kotlin 1.9.24).
3. Menu: Build > Build Bundle(s) / APK(s) > Build APK(s).
4. APK appears in app/build/outputs/apk/debug/app-debug.apk. Copy to phone and install.
5. Press Home > choose "iLauncher" > Always.

Requires Android 12 (API 31) or newer.

## Undo / safety
It is a normal app. To go back: Settings > Apps > Default apps > Home app > pick your old launcher,
or just uninstall iLauncher. Nothing system-level is touched.

## Customise
- Icons: res/drawable-nodpi/ic_<name>.png (192px). Drop in higher-res versions with the same names.
- Icon matching rules: Apps.kt (IconPack.rules) - label regex -> icon name.
- Wallpaper: long-press empty space on the home screen, or replace res/drawable-nodpi/wallpaper.jpg.
- Glass look: Glass.kt (GlassDrawable: CONVEX / CONCAVE / ICON).
- Dynamic Island: Island.kt. Springs: Utils.kt (View.spring).

## Licensing note
The icon sheet and SF Pro font are Apple's. Fine for a personal sideloaded build;
do not publish this APK on Play Store or share it publicly.
