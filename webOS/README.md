# Blitz for LG webOS TV

A sideloadable `.ipk` of the browser edition, wrapped in a webOS TV app. The game
code is not copied: `build.sh` takes `index.html`, `app.js`, `game.js`, the font
and audio data, and `styles.css` straight from [`../HTML`](../HTML), then adds
the webOS manifest and artwork around them.

## Requirements

- An LG TV on **webOS TV 6.0 or newer** (2021+). The game needs Chromium 72+
  features (`globalThis`, class fields); older webOS versions render a blank
  screen.
- One of these install routes:
  - **Developer Mode** (official, needs a free LG developer account), or
  - **Homebrew Channel** on a rooted TV (no account, no expiry).

## Build

```sh
cd webOS
./build.sh
# -> build/com.vicblitz.webos_1.0.0_all.ipk
```

The script needs only `ar`, `tar` and `sed`, no SDK. If LG's CLI is installed
(`npm install -g @webos-tools/cli`) you can build with it instead, which also
minifies the JavaScript:

```sh
USE_ARES=1 ./build.sh
```

Regenerate the icon, large icon and 1920x1080 splash with:

```sh
python3 tools/make_art.py
```

## Install

### Option A: Developer Mode (official)

1. On the TV, install **Developer Mode** from the LG Content Store, sign in with
   an LG developer account and switch **Dev Mode Status** on. The TV reboots.
2. On the computer, install the CLI and register the TV:

   ```sh
   npm install -g @webos-tools/cli
   ares-setup-device       # host: TV IP, port: 9922, user: prisoner, passphrase: from the Developer Mode app
   ares-device -i -d tv    # confirm the connection
   ```

3. Install and launch:

   ```sh
   ares-install -d tv build/com.vicblitz.webos_1.0.0_all.ipk
   ares-launch -d tv com.vicblitz.webos
   ```

4. Remove it with `ares-install -d tv --remove com.vicblitz.webos`.

Developer Mode sessions last 1,000 hours. When one expires, apps installed this
way are removed and must be reinstalled.

### Option B: Homebrew Channel (rooted TV)

Copy the `.ipk` to a USB stick, plug it into the TV and use the install option in
[Homebrew Channel](https://www.webosbrew.org/). Rooting and the channel are
covered at webosbrew.org. Installed this way the app has no session limit.

## Controls

| Remote button | Action |
| --- | --- |
| OK / Enter / Down / Play / Red | Start the game, drop a bomb |
| Back | Return to the title screen; on the title or game-over screen, exit the app |
| Green | Toggle monochrome |
| Yellow / Blue | Faster / slower |
| Home | Exit to the LG launcher (system, cannot be overridden) |

The Magic Remote pointer also works: clicking anywhere drops a bomb. The high
score is kept in `localStorage`, which webOS clears when the app is updated or
removed.

The title screen keeps the original 1981 wording ("PRESS SPACE" / "PRESS 'F1' TO
PLAY"); the remote's OK button does the same thing.

## What the wrapper adds

- `appinfo.json`: app id `com.vicblitz.webos`, entry page `index.html`, 80x80
  icon, 130x130 large icon, splash background.
- `disableBackHistoryAPI: true` so the app receives Back as key code 461 and can
  return to the title screen instead of closing immediately.
- Black `bgColor` and a matching splash so the launch does not flash white.
