package com.vicblitz;

import java.util.Locale;
import java.util.Random;

/**
 * Faithful Java port of the HTML edition's BlitzGame (VIC-20 Blitz).
 * Pure game state: no Android dependencies, so the logic stays testable.
 */
public class BlitzGame {

    public static final int COLS = 22;
    public static final int ROWS = 23;
    public static final int TOTAL_CELLS = COLS * ROWS;

    public static final int STATE_TITLE = 0;
    public static final int STATE_PLAYING = 1;
    public static final int STATE_LANDING = 2;
    public static final int STATE_CRASHING = 3;
    public static final int STATE_GAMEOVER = 4;

    public final int[] screen = new int[TOTAL_CELLS];
    public final int[] colors = new int[TOTAL_CELLS];

    public int bgColor = 1;
    public int borderColor = 1;
    public boolean monochromeMode = false;

    public int state = STATE_TITLE;
    public int score = 0;
    public int bestScore = 0;
    public int bonusPoints = 0;
    public int frameLevel = 0;

    private double baseSpeedInterval = 0.175;
    private double speedInterval = baseSpeedInterval;

    public int startRow = 1;
    public int planeRow = 1;
    public int planeCol = 0;
    public int propA = 29;

    public boolean bombActive = false;
    public int bombRow = 0;
    public int bombCol = 0;
    public int bombPower = 6;

    private final int[][] crashDebris = new int[2][4]; // row, col, char, active
    private int crashTick = 0;
    public float shakeX = 0f;
    public float shakeY = 0f;

    private int landingCol = 0;
    private int landingTick = 0;

    private final Random rng;

    public BlitzGame(Random rng) {
        this.rng = rng;
        clearScreen();
        showTitleScreen();
    }

    public void clearScreen() {
        clearScreen(32, 0);
    }

    public void clearScreen(int fill, int color) {
        java.util.Arrays.fill(screen, fill);
        java.util.Arrays.fill(colors, color);
    }

    public void printAt(String text, int row, int col, int color) {
        printAt(text, row, col, color, false);
    }

    public void printAt(String text, int row, int col, int color, boolean reverse) {
        String s = text.toUpperCase(Locale.ROOT);
        int r = row;
        int c = col;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\n') {
                r += 1;
                c = col;
                continue;
            }
            if (r >= ROWS || c >= COLS) break;

            int code = charToCode(ch);
            if (reverse) code |= 0x80;
            int idx = r * COLS + c;
            screen[idx] = code;
            colors[idx] = monochromeMode ? 0 : color;
            c += 1;
        }
    }

    public static int charToCode(char ch) {
        if (ch >= 'A' && ch <= 'Z') return ch - 64;      // unshifted PETSCII
        if (ch >= '0' && ch <= '9') return ch;
        switch (ch) {
            case '@': return 0;
            case '_': return 100;                         // horizontal bar
            case '!': return 33;
            case '"': return 34;
            case '#': return 35;
            case '$': return 36;
            case '%': return 37;
            case '&': return 38;
            case '\'': return 39;
            case '(': return 40;
            case ')': return 41;
            case '*': return 42;
            case '+': return 43;
            case ',': return 44;
            case '-': return 45;
            case '.': return 46;
            case '/': return 47;
            case ':': return 58;
            case ';': return 59;
            case '<': return 60;
            case '=': return 61;
            case '>': return 62;
            case '?': return 63;
            default: return 32;
        }
    }

    public boolean isBuilding(int ch) {
        return ch < 15; // 0..4 floors, 5..9 damaged, 10..14 spires
    }

    public boolean isCityFlattened() {
        for (int c = 2; c <= 19; c++) {
            for (int r = 3; r <= 21; r++) {
                if (isBuilding(screen[r * COLS + c])) return false;
            }
        }
        return true;
    }

    public void showTitleScreen() {
        state = STATE_TITLE;
        shakeX = 0f;
        shakeY = 0f;
        clearScreen();
        bgColor = 1;
        borderColor = 1;

        int titleColor = monochromeMode ? 0 : 2;   // red
        int cbmColor = monochromeMode ? 0 : 6;     // blue
        int textColor = monochromeMode ? 0 : 4;    // purple
        int barColor = monochromeMode ? 0 : 2;     // red

        printAt("BLITZ", 1, 7, titleColor);
        printAt("(C)", 2, 3, cbmColor);
        printAt("COMMODORE UK", 2, 7, 0);

        printAt("THE OBJECT OF THE GAME", 4, 0, textColor);
        printAt("IS TO FLATTEN THE CITY", 5, 0, textColor);
        printAt("SO THAT  YOU  CAN LAND", 6, 0, textColor);
        printAt("YOUR AEROPLANE  ON THE", 7, 0, textColor);
        printAt("GROUND.   YOU  CONTROL", 8, 0, textColor);
        printAt("THE DROPPING  OF BOMBS", 9, 0, textColor);
        printAt("BY  PRESSING ", 10, 0, textColor);
        printAt(" OK ", 10, 13, 0, true);
        printAt(".", 10, 17, textColor);

        for (int c = 0; c < COLS; c++) {
            int idx = 12 * COLS + c;
            screen[idx] = 32 | 0x80;
            colors[idx] = barColor;
        }
        printAt("PRESS 'OK' TO PLAY", 12, 2, barColor, true);

        if (bestScore > 0) {
            printAt("BEST " + bestScore, 14, 0, textColor);
        }

        // TV control hints (the 1982 original assumed a keyboard)
        printAt("OK / A = DROP BOMB", 16, 0, textColor);
        printAt("LEFT / RIGHT = SPEED", 18, 0, textColor);
        printAt("BACK = PAUSE / TITLE", 20, 0, textColor);
    }

    public void startNewGame() {
        score = 0;
        frameLevel = 0;
        startRow = 1;
        bonusPoints = 0;
        initCityFrame();
    }

    public void initCityFrame() {
        state = STATE_PLAYING;
        clearScreen();
        bgColor = 1;
        borderColor = 1;

        speedInterval = Math.max(0.07, baseSpeedInterval - frameLevel * 0.012);

        planeRow = startRow;
        planeCol = 0;
        propA = 29;
        bombActive = false;

        updateHUD();

        int groundColor = monochromeMode ? 0 : 5; // green
        for (int c = 0; c < COLS; c++) {
            int idx = 22 * COLS + c;
            screen[idx] = 15; // ground bitmap
            colors[idx] = groundColor;
        }

        boolean prevWasTall = false;
        for (int x = 2; x <= 19; x++) {
            int bStyle = rng.nextInt(5);
            int spireStyle = rng.nextInt(5) + 10;

            int maxH = prevWasTall ? 5 : 8;
            int height = rng.nextInt(maxH - 2) + 3;
            prevWasTall = height >= 7;

            for (int y = 0; y <= height; y++) {
                int r = 21 - y;
                if (r <= 2) break;
                int idx = r * COLS + x;
                screen[idx] = (y == height) ? spireStyle : bStyle;
                colors[idx] = 0;
            }
        }
    }

    public void updateHUD() {
        int hudColor = monochromeMode ? 0 : 4; // purple
        String hud = "SCORE " + padEnd(String.valueOf(score), 5)
                + " BEST " + padEnd(String.valueOf(Math.max(score, bestScore)), 4);
        printAt(hud, 0, 0, hudColor);
    }

    private static String padEnd(String s, int n) {
        if (s.length() >= n) return s;
        StringBuilder b = new StringBuilder(s);
        while (b.length() < n) b.append(' ');
        return b.toString();
    }

    public void handleFire() {
        switch (state) {
            case STATE_TITLE:
            case STATE_GAMEOVER:
                startNewGame();
                break;
            case STATE_PLAYING:
                if (!bombActive) {
                    bombActive = true;
                    bombRow = planeRow;
                    bombCol = planeCol + 1;
                    bombPower = 6;
                }
                break;
            default:
                break;
        }
    }

    public void update() {
        switch (state) {
            case STATE_PLAYING:
                updateFlight();
                updateBomb();
                break;
            case STATE_LANDING:
                updateLanding();
                break;
            case STATE_CRASHING:
                updateCrashing();
                break;
            default:
                break;
        }
    }

    private void erasePlane() {
        if (planeRow < ROWS && planeCol < COLS) {
            int tailIdx = planeRow * COLS + planeCol;
            if (screen[tailIdx] == 28) screen[tailIdx] = 32;
        }
        if (planeRow < ROWS && planeCol + 1 < COLS) {
            int noseIdx = planeRow * COLS + planeCol + 1;
            if (screen[noseIdx] == 29 || screen[noseIdx] == 30) screen[noseIdx] = 32;
        }
    }

    private void updateFlight() {
        erasePlane();

        planeCol += 1;

        if (planeCol >= COLS - 1) {
            if (planeRow == 21) {
                triggerLanding();
                return;
            }
            planeCol = 0;
            planeRow += 1;
            if (planeRow > 21) {
                triggerCrash();
                return;
            }
        }

        int checkCol = planeCol + 1;
        if (checkCol < COLS && planeRow < 22) {
            int noseIdx = planeRow * COLS + checkCol;
            int cell = screen[noseIdx];
            if (isBuilding(cell) || cell == 15) {
                triggerCrash();
                return;
            }
        }

        propA = (propA == 29) ? 30 : 29;
        int planeColor = monochromeMode ? 0 : 2; // red

        int tailIdx = planeRow * COLS + planeCol;
        int noseIdx = planeRow * COLS + planeCol + 1;
        if (tailIdx < TOTAL_CELLS) {
            screen[tailIdx] = 28;
            colors[tailIdx] = planeColor;
        }
        if (noseIdx < TOTAL_CELLS) {
            screen[noseIdx] = propA;
            colors[noseIdx] = planeColor;
        }
    }

    private void updateBomb() {
        if (!bombActive) return;

        if (bombCol < 0 || bombCol >= COLS || bombRow < 0 || bombRow >= ROWS) {
            bombActive = false;
            return;
        }

        if (bombRow < ROWS && bombCol < COLS) {
            int oldIdx = bombRow * COLS + bombCol;
            if (screen[oldIdx] == 20) screen[oldIdx] = 32;
        }

        bombRow += 1;

        if (bombRow >= 22) {
            bombActive = false;
            return;
        }

        int cellIdx = bombRow * COLS + bombCol;
        int cell = screen[cellIdx];

        if (cell == 15) {
            bombActive = false;
            return;
        }

        if (isBuilding(cell)) {
            bombPower -= 1;
            score += 1;
            updateHUD();

            if (bombPower <= 0) {
                if (cell < 5) {
                    screen[cellIdx] = cell + 5;
                    colors[cellIdx] = 0;
                } else {
                    screen[cellIdx] = 32;
                }
                bombActive = false;
                return;
            }

            screen[cellIdx] = 20;
            colors[cellIdx] = monochromeMode ? 0 : 6;
            return;
        }

        screen[cellIdx] = 20;
        colors[cellIdx] = monochromeMode ? 0 : 6;
    }

    private void triggerCrash() {
        state = STATE_CRASHING;
        crashTick = 0;

        erasePlane();

        if (bombActive) {
            if (bombRow < ROWS && bombCol < COLS) {
                int bIdx = bombRow * COLS + bombCol;
                if (screen[bIdx] == 20) screen[bIdx] = 32;
            }
            bombActive = false;
        }

        crashDebris[0][0] = planeRow;
        crashDebris[0][1] = Math.min(COLS - 1, planeCol + 1);
        crashDebris[0][2] = 19;
        crashDebris[0][3] = 1;

        crashDebris[1][0] = planeRow;
        crashDebris[1][1] = planeCol;
        crashDebris[1][2] = 31;
        crashDebris[1][3] = 1;
    }

    private void updateCrashing() {
        crashTick += 1;

        if (crashTick <= 16) {
            shakeX = rng.nextFloat() * 33 - 16;
            shakeY = rng.nextFloat() * 25 - 12;
        } else {
            shakeX = 0f;
            shakeY = 0f;
        }

        boolean anyMoving = false;

        for (int i = 0; i < crashDebris.length; i++) {
            int[] d = crashDebris[i];
            if (d[3] == 0) continue;
            anyMoving = true;

            int curIdx = d[0] * COLS + d[1];
            if (screen[curIdx] == d[2]) screen[curIdx] = 32;

            int nextRow = d[0] + 1;
            int nextIdx = nextRow * COLS + d[1];

            if (nextRow >= 22 || isBuilding(screen[nextIdx]) || screen[nextIdx] == 15) {
                screen[curIdx] = d[2];
                colors[curIdx] = monochromeMode ? 0 : 2;
                d[3] = 0;
            } else {
                d[0] = nextRow;
                screen[nextIdx] = d[2];
                colors[nextIdx] = monochromeMode ? 0 : 2;
            }
        }

        if (crashTick >= 16 && (!anyMoving || crashTick > 24)) {
            shakeX = 0f;
            shakeY = 0f;
            triggerGameOver();
        }
    }

    private void triggerLanding() {
        state = STATE_LANDING;
        landingTick = 0;
        landingCol = 2;

        frameLevel += 1;
        startRow = Math.min(10, startRow + 1);
        bonusPoints = (int) Math.floor(score * 0.2) + 1;
        score += bonusPoints;
        updateHUD();
    }

    private void updateLanding() {
        landingTick += 1;

        int manIdx = 21 * COLS + landingCol;
        if (landingCol < 20) {
            screen[manIdx] = 16 + (landingTick % 3);
            colors[manIdx] = monochromeMode ? 0 : 6;
        }

        if (landingTick % 2 == 0 && landingCol < 19) {
            screen[manIdx] = 32;
            landingCol += 1;
        }

        if (landingTick > 30) {
            initCityFrame();
        }
    }

    private void triggerGameOver() {
        state = STATE_GAMEOVER;

        boolean isNewBest = score > bestScore;
        if (isNewBest) bestScore = score;

        clearScreen();
        int textColor = monochromeMode ? 0 : 4; // purple
        int redColor = monochromeMode ? 0 : 2;  // red

        if (isNewBest && bonusPoints == 0) {
            printAt("  BEST SCORE SO FAR !", 3, 0, textColor);
        }

        int baseScore = score - bonusPoints;
        printAt("  YOU SCORED " + baseScore + " POINTS", 5, 0, textColor);

        if (bonusPoints > 0) {
            printAt("  PLUS " + bonusPoints + " BONUS POINTS", 7, 0, textColor);
            printAt("YOU MAY NOW GO ON TO", 9, 1, textColor);
            printAt("    THE NEXT FRAME", 10, 1, textColor);
        }

        int promptRow = (bonusPoints > 0) ? 12 : 8;
        printAt("   PRESS OK TO PLAY", promptRow, 0, textColor);
        printAt("BLITZ", promptRow + 1, 9, redColor);
    }

    // ----- speed -----

    public double getSpeedInterval() {
        return speedInterval;
    }

    public double makeSlower() {
        speedInterval = Math.min(0.35, speedInterval + 0.03);
        return speedInterval;
    }

    public double makeFaster() {
        speedInterval = Math.max(0.08, speedInterval - 0.03);
        return speedInterval;
    }

    public void setBestScore(int best) {
        bestScore = Math.max(0, best);
        updateHUD();
    }

    public int getCrashTick() {
        return crashTick;
    }
}
