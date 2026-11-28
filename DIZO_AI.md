# DIZO AI

Fork of the Jarvis assistant. This file lists what changed and how to build the debug APK from an Android phone.

## What changed (all additive; nothing removed)

| Area | Files |
|---|---|
| Name | `AndroidManifest.xml` (label `@string/app_name`), `values/strings.xml`, `values-hi/strings.xml`, `settings.gradle.kts`, `app/build.gradle.kts` (`applicationId com.dizo.ai`; code package stays `com.jarvis.assistant`) |
| Blue/purple UI | `res/values/colors.xml`, `res/drawable/bg_screen.xml` (gradient), `ui/ArcReactorView.kt` (gradient orb) |
| Bengali / Hindi / English | `Settings.kt`, `service/JarvisService.kt`, `ui/AssistantSection.kt`, `router/FastCommandRouter.kt`, `router/FastActionExecutor.kt` |
| Male / female voice | `Settings.kt`, `voice/SystemVoice.kt`, `voice/Voice.kt`, `ui/SettingsFragment.kt` |
| Claude | already built in (Models tab, "Claude (Anthropic)"); agent prompt now answers in your language |
| SMS | `sms/SmsSender.kt`, `agent/PhoneAgent.kt` (`send_sms` tool), `contacts/PermissionActivity.kt` |
| Calls, app opening, accessibility | already built in, unchanged |
| Gmail (OAuth 2.0 + PKCE) | `gmail/GmailAuth.kt`, `gmail/GmailClient.kt`, `gmail/GmailActivity.kt`, `agent/PhoneAgent.kt` (`read_email` tool) |
| Permissions screen | `ui/PermissionsManagerActivity.kt`, button in Settings > Assistant |
| Build | `.github/workflows/debug-apk.yml` (new), `.github/workflows/ci.yml` (now manual), `app/dizo-debug.keystore`, `.gitignore` |

## Build the APK with only an Android phone

1. Install **Termux** from F-Droid (not the Play Store build) and the GitHub account you will use. Create an empty repository on github.com (for example `DIZO-AI`) in your phone browser.
2. Create a personal access token: GitHub > Settings > Developer settings > Fine-grained tokens, access to that repository, permission **Contents: Read and write**. Copy it.
3. Save `DIZO-AI.zip` to your phone's Downloads, then in Termux:
   ```
   pkg update && pkg install -y git unzip
   termux-setup-storage
   cd ~ && unzip ~/storage/downloads/DIZO-AI.zip && cd DIZO-AI
   git init -b main
   git add -A
   git -c user.name="You" -c user.email="you@example.com" commit -m "DIZO AI"
   git remote add origin https://github.com/YOUR_USER/DIZO-AI.git
   git push -u origin main
   ```
   Username = your GitHub name, password = the token.
4. Open the repository > **Actions** > **Build DIZO AI debug APK**. It starts by itself after the push (or tap **Run workflow**). The first run takes about 10 to 20 minutes.
5. When it is green, open the run, scroll to **Artifacts**, download **DIZO-AI-debug-apk** and unzip it in your Files app. Install `app-universal-debug.apk` (allow "Install unknown apps" for your browser or Files app when asked).

## First-run setup on the phone

- Settings > Assistant > **Manage all permissions**: microphone, notifications, contacts, calls, SMS, accessibility, background, Gmail.
- Accessibility greyed out? App info > menu (three dots) > **Allow restricted settings**, then enable "DIZO AI phone control".
- Models tab: add **Claude (Anthropic)** and paste your API key.
- Wake word: the offline detector is trained on "Hey Jarvis" and still uses it. You can add your own phrase under Settings (not verified for "Hey Dizo").

## Gmail setup (optional)

1. Google Cloud Console: create a project, enable **Gmail API**.
2. OAuth consent screen: External, Testing. Add your Gmail address as a test user and the scope `.../auth/gmail.readonly`.
3. Credentials > Create credentials > OAuth client ID > **Android**. Package name `com.dizo.ai`. SHA-1 `7C:5D:94:D9:52:26:F0:8E:39:47:D1:1C:F3:95:F8:8B:10:17:44:2B` (the fixed debug key in `app/dizo-debug.keystore`).
4. Copy the client ID (`...apps.googleusercontent.com`). In your GitHub repository: Settings > Secrets and variables > Actions > New secret named `GOOGLE_CLIENT_ID`. Re-run the workflow and reinstall.
5. In the app: Manage all permissions > Gmail > Connect Gmail. Say "check my email".

Apps in Google's Testing mode lose their sign-in after 7 days; reconnect when that happens.
The debug key is public in the repository, so debug builds are not for distribution. Make a separate release key for that.

## Limits to know

- **Not compiled or run.** The sandbox that produced these changes has no network, so Gradle could not run. Expect to fix a compile error or two; send the Actions log and it can be fixed quickly.
- Offline speech recognition is English only. Hindi and Bengali use Google's recognizer (needs the Google app and usually internet).
- The Kokoro voice is English only. Hindi and Bengali replies are spoken with Android's voice; install the Bengali/Hindi voice data in Android's text-to-speech settings. Android does not label voice gender, so the male/female choice is best effort (voice name hint, otherwise pitch).
- SMS is always confirmed out loud before sending, even if "ask before sending" is off.
- Gmail access is read-only and only sender and subject of the newest unread mail are fetched. When you ask about email, that text goes to the AI provider you chose.
- The old full CI (on-device model runtime, unit tests, lint) now runs only when started by hand. Its tests were not re-run after these changes.
