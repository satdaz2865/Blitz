package com.vicblitz;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.HandlerThread;
import android.util.Log;
import android.view.Choreographer;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Random;

/**
 * Android TV port of the VIC-20 edition: the original 22x23 character screen,
 * ROM glyphs and sprites, drawn pixel-for-pixel at the display's native
 * resolution on a vsync-locked render thread.
 */
public class GameView extends SurfaceView implements SurfaceHolder.Callback {

    private static final String TAG = "VICBlitz";

    // Logical screen (same aspect as the HTML canvas: 1042 x 736).
    private static final float W = 1042f, H = 736f;
    private static final float CELL_W = W / BlitzGame.COLS;
    private static final float CELL_H = H / BlitzGame.ROWS;

    private static final int[] PALETTE = {
            0xFF000000, 0xFFFFFFFF, 0xFFB33326, 0xFF8CD9D9,
            0xFFA640B3, 0xFF59D933, 0xFF3333BF, 0xFFD9D959,
            0xFFB36626, 0xFFE69959, 0xFFE68080, 0xFFBFF2F2,
            0xFFD999D9, 0xFFA6EB8C, 0xFF8CA6EB, 0xFFF2F2A6
    };

    private static final int SR = 22050;

    private final BlitzGame game;
    private final SharedPreferences prefs;

    // glyphs
    private byte[] romGlyphs = new byte[2048];
    private byte[] spriteGlyphs = new byte[256];
    private final HashMap<Integer, Bitmap> glyphCache = new HashMap<>();
    private float bakedScaleX = 0f, bakedScaleY = 0f;
    private int cellPxW = 1, cellPxH = 1;

    private final Paint gfxPaint = new Paint();
    private final Paint screenPaint = new Paint();
    private final Paint dimPaint = new Paint();
    private final RectF dst = new RectF();

    // audio
    private AudioTrack engineTrack, hitTrack, crashTrack, chimeTrack;
    private boolean muted = false;
    private volatile boolean muteReq = false;

    // input flags (written on UI thread, consumed on render thread)
    private volatile boolean fireReq = false;
    private volatile boolean pauseReq = false;
    private volatile int speedDir = 0;

    private boolean paused = false;
    private double accumulator = 0;
    private int lastBestSaved = -1;

    // loop
    private volatile boolean surfaceValid;
    private volatile boolean activityRunning;
    private RenderThread renderThread;

    public GameView(Context context) {
        super(context);
        prefs = context.getSharedPreferences("vic_blitz", Context.MODE_PRIVATE);
        game = new BlitzGame(new Random());
        int best = prefs.getInt("best", 0);
        if (best > 0) game.setBestScore(best);
        game.showTitleScreen();

        gfxPaint.setAntiAlias(false);
        gfxPaint.setFilterBitmap(false);
        gfxPaint.setDither(false);
        screenPaint.setColor(PALETTE[1]);
        screenPaint.setStyle(Paint.Style.FILL);
        dimPaint.setColor(0xB4000000);
        dimPaint.setStyle(Paint.Style.FILL);

        loadFonts();
        loadAudio();

        getHolder().addCallback(this);
        getHolder().setFormat(PixelFormat.OPAQUE);
    }

    // ------------------------------------------------------------------
    // assets
    // ------------------------------------------------------------------

    private void loadFonts() {
        byte[] rom = readAsset("rom.bin");
        if (rom != null && rom.length >= 2048) romGlyphs = rom;
        byte[] sprites = readAsset("sprites.bin");
        if (sprites != null && sprites.length >= 256) spriteGlyphs = sprites;
    }

    private byte[] readAsset(String name) {
        try (InputStream in = getContext().getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } catch (IOException e) {
            Log.w(TAG, "missing asset " + name, e);
            return null;
        }
    }

    /** Reads the PCM samples out of a 16-bit mono WAV file. */
    private short[] readWav(String name) {
        byte[] b = readAsset(name);
        if (b == null) return null;
        int pos = 12;
        while (pos + 8 <= b.length) {
            String id = new String(b, pos, 4, StandardCharsets.US_ASCII);
            int size = le32(b, pos + 4);
            int dataStart = pos + 8;
            if (id.equals("data")) {
                int n = Math.min(size, b.length - dataStart) / 2;
                short[] s = new short[n];
                for (int i = 0; i < n; i++) s[i] = (short) le16(b, dataStart + i * 2);
                return s;
            }
            pos += 8 + size + (size & 1);
        }
        Log.w(TAG, "no data chunk in " + name);
        return null;
    }

    private static int le16(byte[] b, int i) {
        return (b[i] & 0xFF) | ((b[i + 1] & 0xFF) << 8);
    }

    private static int le32(byte[] b, int i) {
        return (b[i] & 0xFF) | ((b[i + 1] & 0xFF) << 8)
                | ((b[i + 2] & 0xFF) << 16) | ((b[i + 3] & 0xFF) << 24);
    }

    // ------------------------------------------------------------------
    // audio (original embedded recordings + a synthesized landing chime)
    // ------------------------------------------------------------------

    private void loadAudio() {
        engineTrack = makeTrack(readWav("engine.wav"), 0.40f, true, AudioAttributes.CONTENT_TYPE_MUSIC);
        hitTrack = makeTrack(readWav("hit.wav"), 0.75f, false, AudioAttributes.CONTENT_TYPE_SONIFICATION);
        crashTrack = makeTrack(readWav("crash.wav"), 0.90f, false, AudioAttributes.CONTENT_TYPE_SONIFICATION);
        chimeTrack = makeTrack(landingChime(), 0.35f, false, AudioAttributes.CONTENT_TYPE_SONIFICATION);
    }

    private AudioTrack makeTrack(short[] samples, float volume, boolean loop, int contentType) {
        if (samples == null || samples.length == 0) return null;
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(contentType)
                    .build();
            AudioFormat format = new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SR)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build();
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(Math.max(samples.length * 2, 8192))
                    .build();
            t.write(samples, 0, samples.length);
            t.setVolume(volume);
            if (loop) t.setLoopPoints(0, samples.length, -1);
            return t;
        } catch (Exception e) {
            Log.w(TAG, "could not create audio track", e);
            return null;
        }
    }

    /** Square-wave celebration tone, matching the HTML edition's landing chime. */
    private short[] landingChime() {
        int n = (int) (SR * 0.4f);
        short[] s = new short[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            phase += 2 * Math.PI * 554.37 / SR;
            double v = Math.sin(phase) >= 0 ? 1 : -1;
            double env = Math.exp(Math.log(0.001) * t); // exponential ramp to silence
            s[i] = (short) (v * env * 0.9 * 32767);
        }
        return s;
    }

    private void play(AudioTrack t) {
        if (t == null || muted) return;
        try {
            t.stop();
            t.reloadStaticData();
            t.play();
        } catch (Exception e) {
            Log.w(TAG, "playback failed", e);
        }
    }

    private void updateEngine(boolean want) {
        if (engineTrack == null) return;
        boolean playing = engineTrack.getPlayState() == AudioTrack.PLAYSTATE_PLAYING;
        if (want && !playing) {
            try {
                engineTrack.stop();
                engineTrack.reloadStaticData();
                engineTrack.play();
            } catch (Exception e) {
                Log.w(TAG, "engine start failed", e);
            }
        } else if (!want && playing) {
            try {
                engineTrack.stop();
            } catch (Exception ignored) {
            }
        }
    }

    private void audioEvents(int previousState, int previousScore) {
        if (muted) return;
        if (previousState >= 0 && previousState != BlitzGame.STATE_CRASHING
                && game.state == BlitzGame.STATE_CRASHING) {
            play(crashTrack);
        }
        if (previousState >= 0 && game.score > previousScore) play(hitTrack);
        if (previousState >= 0 && previousState != BlitzGame.STATE_LANDING
                && game.state == BlitzGame.STATE_LANDING) {
            play(chimeTrack);
        }
    }

    private void saveBest() {
        int best = game.bestScore;
        if (best != lastBestSaved) {
            lastBestSaved = best;
            prefs.edit().putInt("best", best).apply();
        }
    }

    // ------------------------------------------------------------------
    // glyph baking
    // ------------------------------------------------------------------

    private void rebake(float scaleX, float scaleY) {
        bakedScaleX = scaleX;
        bakedScaleY = scaleY;
        cellPxW = Math.max(1, Math.round(CELL_W * scaleX));
        cellPxH = Math.max(1, Math.round(CELL_H * scaleY));
        glyphCache.clear();
    }

    private Bitmap glyph(int code, boolean useRom, int colorIndex) {
        int key = (useRom ? 1 : 0) << 12 | (code & 0x7F) << 4 | (colorIndex & 0xF);
        Bitmap cached = glyphCache.get(key);
        if (cached != null) return cached;

        byte[] source = useRom ? romGlyphs : spriteGlyphs;
        Bitmap b = Bitmap.createBitmap(Math.max(1, cellPxW), Math.max(1, cellPxH), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        p.setAntiAlias(false);
        p.setColor(PALETTE[colorIndex & 0xF]);

        int w = b.getWidth(), h = b.getHeight();
        int offset = (code & 0x7F) * 8;
        for (int gy = 0; gy < 8; gy++) {
            int bits = source[offset + gy] & 0xFF;
            if (bits == 0) continue;
            int y0 = Math.round(gy * h / 8f);
            int y1 = Math.round((gy + 1) * h / 8f);
            for (int gx = 0; gx < 8; gx++) {
                if ((bits & (0x80 >> gx)) == 0) continue;
                int x0 = Math.round(gx * w / 8f);
                int x1 = Math.round((gx + 1) * w / 8f);
                c.drawRect(x0, y0, x1, y1, p);
            }
        }
        glyphCache.put(key, b);
        return b;
    }

    private void drawGrid(Canvas canvas) {
        boolean inRomMode = game.state == BlitzGame.STATE_TITLE || game.state == BlitzGame.STATE_GAMEOVER;
        for (int row = 0; row < BlitzGame.ROWS; row++) {
            float y = row * CELL_H;
            for (int col = 0; col < BlitzGame.COLS; col++) {
                int idx = row * BlitzGame.COLS + col;
                int raw = game.screen[idx];
                int code = raw & 0x7F;
                boolean reverse = (raw & 0x80) != 0;

                int colorIndex = game.monochromeMode ? 0 : (game.colors[idx] % PALETTE.length);
                float x = col * CELL_W;

                if (reverse) {
                    gfxPaint.setColor(PALETTE[colorIndex]);
                    canvas.drawRect(x, y, x + CELL_W, y + CELL_H, gfxPaint);
                }
                if (code == 32) continue; // blank cell (plus optional reverse bar)
                boolean useRom = inRomMode || row == 0 || code >= 32;
                int inkColor = reverse ? (game.bgColor % PALETTE.length) : colorIndex;

                dst.set(x, y, x + CELL_W, y + CELL_H);
                canvas.drawBitmap(glyph(code, useRom, inkColor), null, dst, gfxPaint);
            }
        }
    }

    /** Draws text using the original ROM glyphs, in grid coordinates. */
    private void drawTextRow(Canvas canvas, String text, int row, int col, int colorIndex) {
        for (int i = 0; i < text.length(); i++) {
            int code = BlitzGame.charToCode(text.charAt(i));
            if (code == 32) continue;
            int c = col + i;
            if (c >= BlitzGame.COLS) break;
            dst.set(c * CELL_W, row * CELL_H, (c + 1) * CELL_W, (row + 1) * CELL_H);
            canvas.drawBitmap(glyph(code, true, colorIndex), null, dst, gfxPaint);
        }
    }

    // ------------------------------------------------------------------
    // rendering
    // ------------------------------------------------------------------

    private void render(Canvas canvas) {
        int vw = canvas.getWidth();
        int vh = canvas.getHeight();
        if (vw <= 0 || vh <= 0) return;

        canvas.drawColor(Color.BLACK);

        // Keep the VIC screen's 1042:736 proportions; letterbox on black.
        float scale = Math.min(vw / W, vh / H);
        if (bakedScaleX <= 0f
                || Math.abs(scale - bakedScaleX) / bakedScaleX > 0.1f
                || Math.abs(scale - bakedScaleY) / bakedScaleY > 0.1f) {
            rebake(scale, scale);
        }
        float ox = (vw - W * scale) / 2f;
        float oy = (vh - H * scale) / 2f;

        canvas.save();
        canvas.translate(ox, oy);
        canvas.scale(scale, scale);

        // The VIC-20 screen itself is white (palette index 1).
        canvas.drawRect(0, 0, W, H, screenPaint);

        if (game.shakeX != 0f || game.shakeY != 0f) {
            canvas.translate(game.shakeX, game.shakeY);
        }

        drawGrid(canvas);

        if (paused) {
            canvas.drawRect(0, 0, W, H, dimPaint);
            drawTextRow(canvas, "PAUSED", 9, 8, 1);
            drawTextRow(canvas, "OK TO RESUME", 12, 5, 4);
            drawTextRow(canvas, "BACK FOR TITLE", 14, 4, 4);
        }

        canvas.restore();
    }

    // ------------------------------------------------------------------
    // lifecycle
    // ------------------------------------------------------------------

    public void resume() {
        activityRunning = true;
        startRenderThread();
    }

    public void pause() {
        activityRunning = false;
        updateEngine(false);
        saveBest();
        stopRenderThread();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        pause();
        for (AudioTrack t : new AudioTrack[]{engineTrack, hitTrack, crashTrack, chimeTrack}) {
            if (t != null) {
                try {
                    t.stop();
                } catch (Exception ignored) {
                }
                t.release();
            }
        }
        engineTrack = hitTrack = crashTrack = chimeTrack = null;
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surfaceValid = true;
        startRenderThread();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceValid = false;
        stopRenderThread();
    }

    private synchronized void startRenderThread() {
        if (!surfaceValid || !activityRunning) return;
        if (renderThread != null && renderThread.isAlive()) return;
        RenderThread t = new RenderThread(getHolder());
        renderThread = t;
        t.start();
    }

    private synchronized void stopRenderThread() {
        RenderThread t = renderThread;
        renderThread = null;
        if (t != null) {
            t.requestStop();
            t.quitSafely();
            try {
                t.join(1500);
            } catch (InterruptedException ignored) {
            }
        }
    }

    private class RenderThread extends HandlerThread {
        private final SurfaceHolder holder;
        private volatile boolean stop;

        RenderThread(SurfaceHolder holder) {
            super("vic-blitz-render");
            this.holder = holder;
        }

        void requestStop() {
            stop = true;
        }

        @Override
        protected void onLooperPrepared() {
            Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback() {
                private long last;

                @Override
                public void doFrame(long frameTimeNanos) {
                    if (stop) return;
                    if (last == 0) last = frameTimeNanos;
                    float dt = (frameTimeNanos - last) / 1_000_000_000f;
                    last = frameTimeNanos;
                    if (dt > 0.1f) dt = 0.1f;
                    update(dt);
                    drawFrame();
                    if (!stop) Choreographer.getInstance().postFrameCallback(this);
                }
            });
        }
    }

    private void drawFrame() {
        Canvas c = null;
        try {
            c = renderThread.holder.lockCanvas();
            if (c != null) render(c);
        } catch (Exception ignored) {
        } finally {
            if (c != null) {
                try {
                    renderThread.holder.unlockCanvasAndPost(c);
                } catch (Exception ignored) {
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // simulation + input
    // ------------------------------------------------------------------

    private void update(float dt) {
        if (pauseReq) {
            pauseReq = false;
            togglePause();
        }
        if (muteReq) {
            muteReq = false;
            muted = !muted;
            if (muted) updateEngine(false);
        }
        int dir = speedDir;
        if (dir != 0) {
            speedDir = 0;
            if (dir > 0) game.makeFaster();
            else game.makeSlower();
        }
        if (fireReq) {
            fireReq = false;
            if (!paused) fire();
        }

        if (!paused) {
            accumulator += dt;
            int guard = 0;
            while (guard++ < 4) {
                double interval = game.getSpeedInterval();
                if (accumulator < interval) break;
                accumulator -= interval;
                int prevState = game.state;
                int prevScore = game.score;
                game.update();
                audioEvents(prevState, prevScore);
                if (prevState != BlitzGame.STATE_GAMEOVER && game.state == BlitzGame.STATE_GAMEOVER) {
                    saveBest();
                }
            }
        }

        boolean wantEngine = !muted && !paused
                && game.state == BlitzGame.STATE_PLAYING;
        updateEngine(wantEngine);
    }

    private void fire() {
        int prevState = game.state;
        int prevScore = game.score;
        game.handleFire();
        audioEvents(prevState, prevScore);
    }

    private void togglePause() {
        if (game.state == BlitzGame.STATE_TITLE || game.state == BlitzGame.STATE_GAMEOVER) return;
        paused = !paused;
        updateEngine(false);
        saveBest();
    }

    private void handleBack() {
        if (paused) {
            paused = false;
            game.showTitleScreen();
            saveBest();
        } else if (game.state == BlitzGame.STATE_TITLE) {
            ((Activity) getContext()).finish();
        } else if (game.state == BlitzGame.STATE_GAMEOVER) {
            game.showTitleScreen();
            saveBest();
        } else {
            paused = true;
            updateEngine(false);
            saveBest();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int kc = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            switch (kc) {
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_SPACE:
                case KeyEvent.KEYCODE_F1:
                case KeyEvent.KEYCODE_BUTTON_A:
                case KeyEvent.KEYCODE_BUTTON_B:
                case KeyEvent.KEYCODE_BUTTON_X:
                case KeyEvent.KEYCODE_BUTTON_L1:
                case KeyEvent.KEYCODE_BUTTON_R1:
                    fireReq = true;
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_MINUS:
                    speedDir = -1;
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    speedDir = 1;
                    return true;
                case KeyEvent.KEYCODE_PLUS:
                case KeyEvent.KEYCODE_EQUALS:
                    speedDir = 1;
                    return true;
                case KeyEvent.KEYCODE_M:
                case KeyEvent.KEYCODE_BUTTON_Y:
                    muteReq = true;
                    return true;
                case KeyEvent.KEYCODE_BUTTON_START:
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                    pauseReq = true;
                    return true;
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_ESCAPE:
                    handleBack();
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    return true; // swallow (no menus to navigate)
                default:
                    break;
            }
        } else if (event.getAction() == KeyEvent.ACTION_UP) {
            // Swallow the key-up for keys we consumed, otherwise Activity's
            // default BACK handling finishes the activity a second time.
            if (kc == KeyEvent.KEYCODE_DPAD_LEFT || kc == KeyEvent.KEYCODE_DPAD_RIGHT
                    || kc == KeyEvent.KEYCODE_BACK || kc == KeyEvent.KEYCODE_ESCAPE) {
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        int src = event.getSource();
        if ((src & (InputDevice.SOURCE_JOYSTICK | InputDevice.SOURCE_GAMEPAD)) != 0) {
            float lt = event.getAxisValue(MotionEvent.AXIS_LTRIGGER);
            float rt = event.getAxisValue(MotionEvent.AXIS_RTRIGGER);
            if (lt > 0.35f || rt > 0.35f) fireReq = true;
            return true;
        }
        return super.onGenericMotionEvent(event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            fireReq = true;
            return true;
        }
        return super.onTouchEvent(event);
    }
}
