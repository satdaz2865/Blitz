# VIC Blitz — Android TV edition

A native Android TV port of the VIC-20 classic **Blitz**, built for the NVIDIA
Shield (and any leanback device / Android TV box). Pure Java + Android Canvas,
no game engine and no external dependencies.

It is a direct port of the HTML edition's game logic and uses the same
extracted VIC-20 ROM glyphs, 8×8 game sprites and original PCM recordings.

## Controls

| Action | TV remote | Gamepad |
|---|---|---|
| Start / drop a bomb | OK | A / B / X / LB / RB / LT / RT |
| Faster / slower | D-PAD right / left | D-PAD right / left |
| Pause / resume | START or BACK | START |
| Main menu | BACK while paused or after game over | BACK while paused or after game over |
| Exit | BACK from the title screen | BACK from the title screen |
| Monochrome display | M (keyboard) | Y |

BACK always steps backwards: **playing → paused → title → exit**. OK resumes
from pause. Touch screens (phones/tablets) also start a game and drop bombs.

## Build

```sh
cd AndroidTV
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Install on the Shield

```sh
adb connect 192.168.0.110:5555
adb -s 192.168.0.110:5555 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s 192.168.0.110:5555 shell am start -n com.vicblitz/.MainActivity
```

The game appears in the Shield launcher under **VIC Blitz**.

## How it works

- `app/src/main/java/com/vicblitz/BlitzGame.java` — the game state machine,
  ported line-for-line from `HTML/game.js` (22×23 character screen, buildings,
  bomb drilling, crash debris, landing bonus, frame progression).
- `app/src/main/java/com/vicblitz/GameView.java` — `SurfaceView` with a
  Choreographer/vsync-locked render thread. Glyphs are baked into coloured
  bitmaps at the display's native resolution (cached per glyph+colour), so the
  art is razor sharp on the Shield's 4K output while the playfield keeps the
  1042:736 VIC screen proportions.
- `app/src/main/assets/` — `rom.bin` (256 ROM glyphs), `sprites.bin`
  (32 custom sprites), and the three original WAV recordings (`engine.wav`,
  `hit.wav`, `crash.wav`). The landing chime is synthesized at startup.
- Best score is stored in `SharedPreferences` (`vic_blitz`).

### Regenerating assets

The runtime assets are generated from the HTML sources:

```sh
node tools/extract_assets.js   # font-data.js / audio-data.js -> assets
python3 tools/make_art.py       # TV banner + launcher icons
```
