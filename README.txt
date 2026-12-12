WHITEKID RACER v1.2  -  3D anime-style racing game (Kotlin + libGDX)
Android APK + Desktop jar, built by GitHub Actions (same flow as Whitekid VPN).

NEW IN 1.2
- 4 cars to buy (Sakura Sprinter, Drift Demon, Mud Beast, Thunder GT), each with its own stats and body shape.
- Time Trial with a GHOST of your best lap (saved on the device), both tracks.
- Championship: 4 rounds alternating Sakura Circuit and Mud Valley, points table, trophy + prize.
- Difficulty (Easy / Normal / Hard) with matching coin rewards.
- Boost pads (cyan) and jump ramps (yellow, Mud Valley) with air time and hard-landing damage.
- Gears and RPM engine sound, gear display, slipstream bonus behind rivals.
- Real headlights at sunset, night and in rain.
- Reset car (R key / R button), wrong-way warning, rotating tips.
- Stats screen + 8 achievements (+250 coins each).
- Tilt steering option on Android (normal / inverted), vibration on crashes.

(1.1: off-road Mud Valley, damage, mud/water, adaptive AI, two commentators, Japanese environment, drift nitro.)

HOW TO BUILD
1. Create a GitHub repo and upload ALL files from this zip (keep folders), including
   .github/workflows/build.yml  (or upload the zip + build.yml, the workflow unzips it).
2. Actions tab -> "Build Whitekid Racer" -> wait for the green tick.
3. Download artifact "Whitekid-Racer-APK" -> install the .apk.
   Desktop: artifact "Whitekid-Racer-Desktop" -> java -jar WhitekidRacer-Desktop.jar

CONTROLS
Android: on-screen buttons (< > steer, GAS, BRAKE, NITRO, DRIFT, R reset)
Desktop: WASD/Arrows drive, SHIFT nitro, SPACE drift, C camera, R reset, P/ESC pause, M music
