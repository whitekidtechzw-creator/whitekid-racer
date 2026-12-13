WHITEKID RACER v2.0  -  3D anime-style racing game (Kotlin + libGDX)
Android APK + Desktop jar, built by GitHub Actions (same flow as Whitekid VPN).

NEW IN 2.3
- Cooler 3D environment: metal guard rails with reflector lights, glowing ad boards, and a grandstand with a crowd and roof at the start line; stronger sun/ambient contrast.
- New app icon: the WHITEKID RACER blue car logo (Android adaptive + round icons, desktop window icon).
- Build log now prints the exact Kotlin compile errors in a separate "Show compile errors" step when a build fails.

NEW IN 2.2 (REAL 3D CAR MODELS)
- Cars are now real 3D models loaded from .obj files (assets/models): Kenney race car for Sakura Sprinter, Drift Demon, Mud Beast
  and Quaternius sports car for Thunder GT, Kitsune RX, Oni Hyper. Paint colour, damage tint and neon underglow still work.
- The window glass of each model cracks, frosts over and shatters, with crack lines generated on the model's real windows.
- If a model fails to load the game falls back to the old built-in cars.
- Models are CC0 (see models/CREDITS.txt).

NEW IN 2.1 (REALISTIC GRAPHICS)
- Houses rebuilt: tiled gable roofs with ridge caps, foundations, framed glossy windows (some lit), wooden doors with porches,
  balconies, garages + driveways, chimneys, solar panels, AC units, garden bushes, fences and garden paths. 4 house types.
- Trees with root flare and layered canopies, roadside bushes, sakura petal rings, paddy fields, patchy grass.
- Roads: edge lines, asphalt patches, gutters; utility poles with transformers and power lines on Sakura Circuit.
- Soft ground shadows under houses and trees, a fill light, gradient sky with matching fog/haze, twinkling stars at night,
  hazy blue mountains with forest belts, glossy car paint and glass with sun highlights, thinner outlines,
  extra car details (grille, number plate, door seams, mirrors).

NEW IN 2.0
- New app icon: anime driver in a jacket + anime car (adaptive + round icons), same art on the main menu and desktop window.
- BREAKING GLASS: the cabin glass cracks at 20% damage, breaks up at 40%, shatters at 65%. Flying glass shards, glass sound,
  crack overlays on the car, cracked windscreen + wipers in cockpit view. Windows stay broken after repairs.
- More damage: dented/tilted body, body-panel debris, smoke and fire (as before), CAR STATUS panel (body, tyres, glass).
- FPS tools: live FPS counter + frame-time graph (F key), FPS limit (30/60/90/120/MAX on desktop, 30/60 on Android),
  VSync, AUTO QUALITY (drops heavy effects when FPS is low).
- Realism: automatic 6-speed gearbox with rpm, shift power-cut and torque curve, rpm bar, tyre wear (grip drops),
  suspension squat/dive, brake lights, headlight beams, skid marks, race start lights.
- New track NEON HARBOR (skyscrapers, containers, neon pylons) + time trial + 3 new missions + 2 achievements.
- 2 new cars: KITSUNE RX and ONI HYPER (6 cars, each with its own body kit) + underglow colour choice.
- Settings: FPS counter/limit, vsync, auto quality, mph/km/h, camera shake.
- Cockpit camera (C key, 3rd mode) now has dashboard, pillars and a steering wheel that turns.


EARLIER: 1.2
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
Desktop: WASD/Arrows drive, SHIFT nitro, SPACE drift, C camera, F fps, R reset, P/ESC pause, M music
