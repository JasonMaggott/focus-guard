# Focus Guard

A small Android app that blocks apps on one phone.

- **YouTube**: counts watch time each day. When the daily limit is reached, YouTube is blocked until 00:00 the next day.
- **Google app**: block it for 15 min, 30 min, 1 hour, 2 hours, or until 00:00 the next day.
- **Internet apps**: block Chrome, Samsung Internet, Firefox, Edge, Opera, Brave, DuckDuckGo and other browsers in the same way.
- **PIN lock** (optional): a PIN is needed to end a block early or change the YouTube limit.

The app has no internet permission. All data stays on the phone.

## Build the APK in the cloud (GitHub Actions)

Use this if this computer cannot run Android Studio. GitHub builds the APK for free and gives you a download link. You do not need to install anything.

1. Go to github.com and log in. Make a free account if you do not have one.
2. Open github.com/new. Type a name, for example `focus-guard`. Choose **Private**. Click **Create repository**.
3. On the next page, click **uploading an existing file**.
4. Open the `app-blocker` folder in Finder.
5. Press **Cmd + Shift + .** (dot). This shows hidden files. Keep this Finder window open.
6. In the Finder window, press **Cmd + A** to select all files and folders. Do not select the `app-blocker` folder itself, only what is inside it.
7. Drag all selected items into the GitHub page, into the box that says "Drag files here".
8. Wait until all files are listed. Type a short note in the box at the bottom, for example "first upload". Click the green **Commit changes** button.
9. Click the **Actions** tab at the top of the GitHub page.
10. Click **Build Focus Guard APK**. If you see **Run workflow**, click it, then click the green **Run workflow** button. A push starts the build by itself too.
11. Wait 2 to 4 minutes. The build is done when a green tick shows.
12. Click the build name. On the page that opens, click **Focus-Guard-APK** under **Artifacts**. Your browser downloads a file named `Focus-Guard-APK.zip`.
13. Unzip the download. Inside is `FocusGuard.apk`. Send this file to the phone and install it.

The APK is a debug build. It is signed with a standard debug key, so the phone installs it without extra steps. Android may show a warning that the app is not from the Play Store. Tap **Install anyway**.

The workflow file is `.github/workflows/build-apk.yml`.

### Other way: send the files with Terminal

Use this only if you know how to use Terminal.

```bash
cd app-blocker
git init -b main
git add -A
git commit -m "Focus Guard app"
git remote add origin https://github.com/YOUR-NAME/YOUR-REPO.git
git push -u origin main
```

GitHub asks for your user name and a password. Use a **personal access token** as the password. Make one at GitHub: Settings > Developer settings > Personal access tokens > Tokens (classic) > Generate new token (classic) > tick **repo**.

## Build the APK on this computer

You need Android Studio, or a JDK 17 and the Android SDK (platform 34).

**Android Studio**

1. Install Android Studio.
2. Open the `app-blocker` folder.
3. Wait for Gradle to finish loading.
4. Click **Build > Build App Bundle(s) / APK(s) > Build APK(s)**.
5. The APK is at `app-blocker/app/build/outputs/apk/debug/app-debug.apk`.

**Command line**

```bash
cd app-blocker
./gradlew assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

## Install on the phone

1. Copy `app-debug.apk` to the Android phone.
2. Tap the file. Allow "Install unknown apps" for the app that opens it (Files or Chrome).
3. Install and open **Focus Guard**.

## Set up on the phone

Do these steps on your wife's phone, once.

1. Open Focus Guard.
2. Tap **Allow** on **Usage access** and turn Focus Guard on. This lets the app see which app is on screen and for how long.
3. Tap **Allow** on **Display over other apps** and turn Focus Guard on. This lets the app cover a blocked app with a full-screen panel.
4. Tap **Allow** on **Notifications**.
5. In phone Settings, set Focus Guard to **Unrestricted** battery use, so Android does not stop it.
6. In Focus Guard, type the YouTube daily limit in minutes and tap **Save limit**. Use 0 for no limit.
7. Tap **Set PIN** and choose a PIN. Keep it to yourself.
8. Press the home button and open YouTube once. The notification "Focus Guard is on" must show.

## Daily use

- YouTube is blocked by itself when the daily limit is reached. The counter resets at 00:00.
- Use the **Google app** and **Internet apps** cards to start a block. Pick a time length or **Until tomorrow**.
- A blocked app shows a full-screen panel. Tap **Go to home screen** to leave it.
- To end a block early, open Focus Guard, tap **End block now**, and enter the PIN.
- The YouTube limit is blocked until 00:00. Increase the limit only if you want a higher limit for the next day.

## Limits

- A blocked app can stay open in the background. It is covered again when it comes to the front.
- Picture-in-picture video is not covered. Turn off picture-in-picture for YouTube in phone Settings if needed.
- Someone can still uninstall Focus Guard, clear its data, or turn off the permissions in phone Settings. A normal app cannot stop that. Keep the PIN to yourself.
- Some phone brands stop background apps. Set Focus Guard to **Unrestricted** battery use.
- After the phone restarts, Focus Guard starts again by itself. If it does not, open the app once.

## Files

- `app/src/main/java/com/focusguard/appblocker/MainActivity.java`: control screen.
- `app/src/main/java/com/focusguard/appblocker/MonitorService.java`: counts YouTube time, starts blocks, shows the block panel.
- `app/src/main/java/com/focusguard/appblocker/Prefs.java`: saved settings, limits, PIN.
- `app/src/main/java/com/focusguard/appblocker/BootReceiver.java`: starts the service after a restart.
