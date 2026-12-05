# VIC-20 Blitz (1981) — Web, macOS, Windows & webOS TV Ports

A reverse-engineered recreation of the legendary 1981 Commodore VIC-20 classic **Blitz** (written by Simon N. Taylor, published by Commodore UK / Taysoft).

<p align="center">
  <img src="screenshot.png" alt="VIC Blitz Gameplay Screenshot" width="720">
</p>

This repository contains a standalone browser edition, two native ports and a TV package; no emulator is required:
* **Web (HTML/CSS/JavaScript)**: Responsive browser game in [`HTML/`](HTML/). Play it online at **https://blitz-vic20.vercel.app**, or open `HTML/index.html` directly; no build or server is needed. The page is just the game canvas, scales to fit phones in portrait and landscape, and shakes the screen on a crash.
* **macOS (AppKit / Swift)**: Runs on Apple Silicon (arm64) and Intel (x86_64) Macs. Pre-built bundle: [`macOS/VIC Blitz.app`](macOS/VIC%20Blitz.app).
* **Windows (Win32 / C)**: Pure native 64-bit Windows GUI executable with GDI graphics and WaveOut audio. Pre-built executable: [`Windows/VIC_Blitz.exe`](Windows/VIC_Blitz.exe).
* **Android TV (Java / Canvas)**: Native leanback game for the NVIDIA Shield and other Android TV boxes, with remote and gamepad controls. Source and APK build instructions in [`AndroidTV/`](AndroidTV/).
* **webOS TV (LG)**: Sideloadable `.ipk` wrapping the browser edition, built by [`webOS/build.sh`](webOS/build.sh). Runs on 2021+ LG TVs via Developer Mode or Homebrew Channel; see [`webOS/README.md`](webOS/README.md).

---

## Features & Authenticity

* **Exact VIC-20 Visuals**: Authentic 22×23 character matrix with the characteristic 1.48:1 CRT non-square pixel aspect ratio.
* **Original 8×8 Custom Bitmaps**: Extracted directly from the original `blitz.prg` binary:
  - 5 building floor styles with windows
  - 5 damaged floor variations
  - 5 decorative roof spires
  - Textured green ground line
  - Red 2-character biplane with animated propeller
  - Falling bomb with stabilization fins
  - Animated walking pilot celebration sequence
  - Impact craters and falling crash debris
* **Commodore Character Generator ROM**: Authentic Commodore VIC-20 ROM typography for the title screen, instructions, HUD, and high-score screens.
* **Authentic VIC-I (MOS 6561) Audio**:
  - **Biplane Engine Hum**: 16-bit pseudo-random noise toggling between 364.6 Hz and 272.7 Hz, reproducing the low-frequency mechanical engine chug.
  - **5-Row Floor Penetration Drill**: Voice 2 square-wave synthesizer using Simon Taylor's exact formula `254 - f*20`, producing rising staccato beeps (~85 Hz → ~107 Hz → ~142 Hz → ~211 Hz → ~412 Hz) as the bomb drills down through the city.
  - **Crash Explosion**: Noise burst at ~989.6 Hz with screen shake and linear volume decay.
  - **Landing Fanfare**: Victory engine ramp and celebratory chimes.
* **Mathematically Achievable Progression**: Level 1 skyline generation is calibrated so that every generated layout is 100% completable. Clearing a level lands the plane on Runway Row 21, awards a 20% score bonus, and advances to the next frame with progressive difficulty.
* **Keyboard Controls**:
  - <kbd>Space</kbd> / <kbd>Return</kbd> / <kbd>Down Arrow</kbd> / <kbd>F1</kbd>: Drop bomb / Start game
  - <kbd>Esc</kbd>: Exit to Title Menu
  - <kbd>M</kbd>: Toggle between Full Color and Monochrome Green/Black modes
  - <kbd>+</kbd> / <kbd>-</kbd>: Adjust game speed in real time
* **LG TV Remote** (webOS build):
  - <kbd>OK</kbd> / <kbd>Down</kbd> / <kbd>Play</kbd> / <kbd>Red</kbd>: Drop bomb / Start game
  - <kbd>Back</kbd>: Exit to Title Menu, then exit the app
  - <kbd>Green</kbd>: Toggle color mode; <kbd>Yellow</kbd> / <kbd>Blue</kbd>: Adjust speed

---

## Repository Structure

```
.
├── README.md               # Project documentation
│
├── HTML/                   # Standalone browser edition
│   ├── index.html          # Open directly in a modern browser
│   ├── app.js              # Pixel renderer, audio and browser controls
│   ├── game.js             # Game simulation
│   ├── font-data.js        # VIC-20 ROM glyphs and game sprites
│   ├── audio-data.js       # Embedded original engine, hit and crash recordings
│   ├── styles.css          # Responsive styling
│   ├── game.test.mjs       # Node.js built-in test suite
│   └── README.md           # Browser edition instructions
│
├── macOS/                  # Native macOS AppKit/Swift Port
│   ├── VIC Blitz.app       # Pre-built standalone macOS application bundle
│   ├── main.swift          # AppKit delegate, event handling, and game loop
│   ├── BlitzGame.swift     # Complete game state machine, physics & rules
│   ├── BlitzView.swift     # Custom NSView with CRT aspect ratio & character blitter
│   ├── BlitzAudio.swift    # Low-latency AVAudioEngine real-time audio mixer
│   ├── AudioData.swift     # Embedded PCM audio buffers (22,050 Hz)
│   ├── FontData.swift      # 256 Commodore ROM glyphs + 32 custom game sprites
│   ├── Info.plist          # macOS bundle configuration
│   ├── AppIcon.icns        # High-res retro macOS application icon
│   └── build.sh            # One-command macOS build script
│
├── Windows/                # Native Windows Win32/C Port
│   ├── VIC_Blitz.exe       # Pre-built standalone 64-bit Windows executable
│   ├── main.c              # Pure Win32 C implementation (GDI + WaveOut)
│   ├── font_data.h         # Extracted 8x8 ROM glyphs and custom sprites
│   ├── audio_data.h        # Embedded PCM audio buffers
│   ├── resource.rc         # Windows application icon and version metadata
│   ├── app.ico             # Windows multi-resolution icon (16x16 to 256x256)
│   ├── build.sh            # MinGW-w64 cross-compilation script (macOS/Linux)
│   └── build.bat           # Windows command prompt build script (GCC/MinGW)
│
├── webOS/                  # Sideloadable LG webOS TV Package
│   ├── appinfo.json        # webOS manifest (id, entry page, icons, splash)
│   ├── icon.png            # 80x80 launcher icon
│   ├── largeIcon.png       # 130x130 large launcher icon
│   ├── splash.png          # 1920x1080 launch screen
│   ├── build.sh            # Builds build/com.vicblitz.webos_1.0.0_all.ipk
│   ├── tools/make_art.py   # Regenerates the icons and splash (no dependencies)
│   └── README.md           # Build, Developer Mode and Homebrew install steps
│
└── tools/                  # Reverse-Engineering Utilities
    ├── blitz.prg           # Original 1981 Commodore VIC-20 PRG tape dump
    ├── analyze_prg.py      # Tape structure analysis & sprite extractor
    └── disasm.py           # 6502 disassembler utility
```

---

## How to Build & Run

### Web

Play online at https://blitz-vic20.vercel.app, or open `HTML/index.html` in a modern browser. No build step, local server, or external assets are required.

The web edition is hosted on Vercel as a static site. To publish changes, run this from the `HTML/` folder (requires `npx vercel login` once):

```sh
npx vercel deploy --prod --yes
```

Run the game simulation tests from the repository root with Node.js:
```bash
node --test HTML/game.test.mjs
```

### macOS

#### Pre-Built App
Double-click `macOS/VIC Blitz.app` or run:
```bash
open "macOS/VIC Blitz.app"
```

#### Compiling from Source
Requires Xcode Command Line Tools (`xcode-select --install`):
```bash
cd macOS
./build.sh
open "VIC Blitz.app"
```

---

### Android TV

Requires JDK 21 and the Android SDK (see `AndroidTV/local.properties`):

```bash
cd AndroidTV
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew :app:assembleDebug
adb connect <shield-ip>:5555
adb -s <shield-ip>:5555 install -r app/build/outputs/apk/debug/app-debug.apk
```

Controls: OK/A drops bombs and starts a game, D-pad left/right changes the
speed, START or BACK pauses, and BACK steps back to the title screen and
then exits. Details in [`AndroidTV/README.md`](AndroidTV/README.md).

---

### Windows

#### Pre-Built Executable
Run `Windows/VIC_Blitz.exe` directly on any 64-bit Windows PC (Windows 7, 8, 10, 11). No install, no runtime, no external DLLs needed.

#### Compiling from Source on Windows (MinGW / GCC)
```cmd
cd Windows
build.bat
```

#### Cross-Compiling for Windows on macOS / Linux (MinGW-w64)
```bash
# On macOS: brew install mingw-w64
cd Windows
./build.sh
```

---

### webOS TV (LG)

Build the sideloadable package (no SDK required):
```sh
cd webOS
./build.sh
# build/com.vicblitz.webos_1.0.0_all.ipk
```

Install it over Developer Mode or the Homebrew Channel; the full walkthrough is in [`webOS/README.md`](webOS/README.md). With the official CLI registered to the TV:
```sh
ares-install -d tv build/com.vicblitz.webos_1.0.0_all.ipk
ares-launch -d tv com.vicblitz.webos
```

---

## Reverse-Engineering Highlights

1. **Tape Extraction (`blitz.prg`)**:
   Extracted from original tape timings into a 3,569-byte binary with load address `$1001` (4097 decimal, VIC-20 BASIC RAM start for an unexpanded 5KB machine).
2. **Decompilation**:
   Reconstructed all 65 lines of BASIC V2 and embedded machine code routines, extracting Simon Taylor's original screen RAM offsets, Voice 2 drill formulas (`254 - f*20`), and screen shake logic (`poke 36865, rnd(3)+38 : poke 36864, rnd(3)+12`).
3. **ROM vs. RAM Glyph Separation**:
   In the original game, `$9005` was toggled between character ROM mode (menus) and RAM sprite mode (gameplay). Both the macOS and Windows ports cleanly resolve this by separating the 256-glyph Commodore ROM font from the 32 in-game custom 8×8 sprites.
4. **5-Row Drilling Physics**:
   A bomb does not just delete one cell; it drills downward through up to 5 floors, escalating in pitch with each floor penetrated, before leaving a damaged floor remnant on the 6th floor.

---

## License & Credits

* Original 1981 game by **Simon N. Taylor**, published by **Commodore UK / Taysoft**.
* Reverse-engineered, modernized, and ported natively for macOS and Windows.
