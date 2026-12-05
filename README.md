# Android UI Inspector Pro

Real UI inspector for Android (Kotlin + Jetpack Compose + Room + AccessibilityService).
Inspects **other apps'** screens and exports JSON / XML / PNG / HTML / Markdown report / Flutter spec + Dart skeleton.
No mock data: every value shown comes from the Accessibility API or the screenshot, and anything that could not be read is shown as *unavailable*.

مفتش واجهات حقيقي لأندرويد. كل القيم المعروضة مستخرجة فعلياً، وما تعذّر الوصول إليه يظهر «غير متاح».

## Build on GitHub (no local setup) / البناء على GitHub
1. Create an empty repo on GitHub, then from this folder:
   ```bash
   git init && git add . && git commit -m "Android UI Inspector Pro"
   git branch -M main
   git remote add origin https://github.com/<USER>/<REPO>.git
   git push -u origin main
   ```
2. Open the **Actions** tab → *Build APK*. When it finishes, download the artifact **AndroidUIInspectorPro-apk**
   (`app-debug.apk` and `app-release.apk`).
3. Tag `v1.0.0` (`git tag v1.0.0 && git push --tags`) to also publish the release APK on the Releases page.

The workflow generates a throw-away self-signed keystore so `app-release.apk` is installable.
For Play Store distribution, replace it with your own keystore stored in GitHub Secrets.
Local build: `gradle assembleRelease` (Gradle 8.9, JDK 17, Android SDK 34).

## Usage / طريقة الاستخدام
1. Install the APK, open it, press **Enable** and accept the consent dialog → enable *Android UI Inspector Pro* in Accessibility settings.
2. Home → **Start inspecting** (or tap an app in **Apps**, which launches it). A floating panel appears (drag with ⠿).
3. Open the target screen, then:
   - **Capture**: saves the element tree + screenshot (Android 11+) and color analysis.
   - **Pick**: captures, then lets you tap any element on the live screen to see its details; **Open details** jumps into the app.
4. **Inspector** tab: *Preview* (tap to select, show all bounds), *Tree* (collapse, search by text / ID / class), *Details* (all properties, parent / children navigation, unavailable list).
5. Share icon → export JSON, XML, PNG, HTML report, Flutter spec (JSON), Flutter Dart skeleton, detailed Markdown report.
6. **History** → open / delete / **Compare** two captures (added, removed, changed elements).

## Architecture
```
service/InspectorService   AccessibilityService: floating panel, window selection, screenshot, capture pipeline
service/TreeBuilder        AccessibilityNodeInfo → List<UiNode> (flat, pre-order, parent/children indices)
service/ColorAnalyzer      estimates background / text colors from pixels, masks password fields in the PNG
service/PickOverlay        TYPE_ACCESSIBILITY_OVERLAY: tap-to-select + highlight
data/Db.kt                 Room (metadata) + files (tree JSON, PNG) – avoids the 2 MB cursor limit
model/UiNode.kt            Capture / UiNode / hit-testing
export/*                   JSON, XML, HTML, Markdown, FlutterSpec (layout inference), Diff
ui/*                       Compose screens, dark theme, EN/AR (per-app locale)
```

## Privacy & limits / الخصوصية والحدود
- Never bypasses FLAG_SECURE: on secure screens the tree is read but the screenshot fails and a note is stored.
- Password fields and editable-field content are redacted and painted over in the screenshot.
- Android 9–10: element tree works, screenshot does not (system API starts at Android 11). Text size needs Android 13+.
- Not exposed by Accessibility: fonts, padding/margin values, radius, elevation, gradients, image sources.
  Colors are estimates, spacing is computed from bounds, Flutter layout (Column/Row/Stack) is inferred.
- Compose apps expose semantics only; WebView exposes DOM text nodes when the page provides them.
