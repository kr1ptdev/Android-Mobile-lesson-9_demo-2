package com.example.demo2;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.ArrayList;
import java.util.List;

public class ArkanoidSurfaceView extends SurfaceView implements SurfaceHolder.Callback {

    public interface OnGameEventListener {
        void onBrickCountEvent(int brickCount);
        void onBottomCollision();
        void onCollision();
    }

    private final List<OnGameEventListener> listeners = new ArrayList<>();
    private RenderThread renderThread;

    public ArkanoidSurfaceView(Context context) {
        super(context);
        initView();
    }

    public ArkanoidSurfaceView(Context context, AttributeSet attrs) {
        super(context, attrs);
        initView();
    }

    public ArkanoidSurfaceView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        initView();
    }

    private void initView() {
        getHolder().addCallback(this);
    }

    public void addGameEventListener(OnGameEventListener listener) {
        listeners.add(listener);
    }

    public void removeGameEventListener(OnGameEventListener listener) {
        listeners.remove(listener);
    }

    private void notifyCollision() {
        post(new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < listeners.size(); i++) {
                    listeners.get(i).onCollision();
                }
            }
        });
    }

    private void notifyBottomCollision() {
        post(new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < listeners.size(); i++) {
                    listeners.get(i).onBottomCollision();
                }
            }
        });
    }

    private void notifyBrickCount(final int count) {
        post(new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < listeners.size(); i++) {
                    listeners.get(i).onBrickCountEvent(count);
                }
            }
        });
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        renderThread = new RenderThread();
        renderThread.start();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        RenderThread t = renderThread;
        if (t == null) {
            return;
        }
        t.recalculateSizes(width, height);
        t.createSubstrate();
        if (!t.isBegun()) {
            t.init();
            t.beginWork();
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        stopThread();
    }

    public void stopThread() {
        RenderThread t = renderThread;
        renderThread = null;
        if (t != null) {
            t.stopRun();
        }
    }

    public void newGame() {
        RenderThread t = renderThread;
        if (t != null) {
            t.init();
        }
    }

    public void resetBall() {
        RenderThread t = renderThread;
        if (t != null) {
            t.resetBall();
        }
    }

    public void movePlatformLeftByPixels(float pixels) {
        RenderThread t = renderThread;
        if (t != null) {
            t.movePlatformLeft(1 + (int) (pixels / 4f));
        }
    }

    public void movePlatformRightByPixels(float pixels) {
        RenderThread t = renderThread;
        if (t != null) {
            t.movePlatformRight(1 + (int) (pixels / 4f));
        }
    }
    private class RenderThread extends Thread {

        private static final int CELL_EMPTY = 0;
        private static final int CELL_BRICK = 1;
        private static final int CELL_STILL_BRICK = 2;

        private static final int BRICK_SIZE_X = 6;
        private static final int BRICK_SIZE_Y = 3;
        private static final int BALL_SIZE = 3;
        private static final int PLATFORM_SIZE_X = 18;
        private static final int PLATFORM_SIZE_Y = 3;
        private static final int TIME_INTERVAL_MS = 1000;

        private volatile boolean running = true;
        private boolean begun = false;

        private int widgetWidth;
        private int widgetHeight;
        private int countX;
        private int countY;
        private float cellSize;
        private float gridWidth;
        private float gridHeight;
        private float boardOffsetX;
        private float boardOffsetY;

        private int[][] gameArray;
        private int platformCellX;
        private int platformCellY;
        private int breakableCount;

        private float ballX;
        private float ballY;
        private boolean forwardX = true;
        private boolean forwardY = false;
        private float dx = 1f;
        private float dy = 1f;
        private float speedPxPerSec;

        private Bitmap substrate;
        private Bitmap textureTile;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        synchronized void beginWork() {
            begun = true;
            notifyAll();
        }

        synchronized boolean isBegun() {
            return begun;
        }

        void stopRun() {
            running = false;
            interrupt();
        }

        synchronized void recalculateSizes(int w, int h) {
            widgetWidth = w;
            widgetHeight = h;
            boolean landscape = w >= h;
            countX = landscape ? 100 : 57;
            countY = landscape ? 57 : 100;
            float boardW = w * 0.8f;
            float boardH = h * 0.8f;
            cellSize = Math.min(boardW / countX, boardH / countY);
            gridWidth = cellSize * countX;
            gridHeight = cellSize * countY;
            boardOffsetX = (w - gridWidth) / 2f;
            boardOffsetY = (h - gridHeight) / 2f;
            speedPxPerSec = cellSize * 18f;
            textureTile = createTextureTile();
        }

        private Bitmap createTextureTile() {
            Bitmap bm = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            Paint p = new Paint();
            c.drawColor(Color.rgb(40, 40, 48));
            p.setColor(Color.rgb(60, 60, 72));
            for (int i = -64; i < 64; i += 16) {
                c.drawLine(i, 0, i + 64, 64, p);
            }
            return bm;
        }

        synchronized void createSubstrate() {
            if (widgetWidth <= 0 || widgetHeight <= 0) {
                return;
            }
            substrate = Bitmap.createBitmap(widgetWidth, widgetHeight, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(substrate);
            c.drawColor(Color.rgb(30, 30, 36));
            if (textureTile != null) {
                int tw = textureTile.getWidth();
                int th = textureTile.getHeight();
                for (int row = 0; row < widgetHeight / th + 1; row++) {
                    for (int col = 0; col < widgetWidth / tw + 1; col++) {
                        c.drawBitmap(textureTile, col * tw, row * th, paint);
                    }
                }
            }
            paint.setColor(Color.rgb(245, 222, 120));
            c.drawRect(boardOffsetX, boardOffsetY,
                    boardOffsetX + gridWidth, boardOffsetY + gridHeight, paint);
        }

        synchronized void init() {
            gameArray = new int[countY][countX];
            platformCellX = (countX - PLATFORM_SIZE_X) / 2;
            platformCellY = countY - PLATFORM_SIZE_Y - 2;
            breakableCount = 0;
            int brickCols = countX / BRICK_SIZE_X;
            int brickRows = Math.min(10, countY / BRICK_SIZE_Y / 2);
            int half = (brickCols + 1) / 2;
            for (int br = 0; br < brickRows; br++) {
                for (int bc = 0; bc < half; bc++) {
                    int rnd = (int) (Math.random() * 100);
                    int type = CELL_EMPTY;
                    if (rnd < 55) {
                        type = CELL_BRICK;
                    } else if (rnd < 65) {
                        type = CELL_STILL_BRICK;
                    }
                    if (type == CELL_EMPTY) {
                        continue;
                    }
                    int row = br * BRICK_SIZE_Y;
                    int c1 = bc * BRICK_SIZE_X;
                    int c2 = (brickCols - 1 - bc) * BRICK_SIZE_X;
                    fillBrick(row, c1, type);
                    if (c1 != c2) {
                        fillBrick(row, c2, type);
                    }
                }
            }
            resetBall();
            dx = 0.8f + (float) Math.random() * 1.2f;
            dy = 0.8f + (float) Math.random() * 1.2f;
        }

        private void fillBrick(int row, int col, int type) {
            for (int r = row; r < row + BRICK_SIZE_Y && r < countY; r++) {
                for (int c = col; c < col + BRICK_SIZE_X && c < countX; c++) {
                    gameArray[r][c] = type;
                }
            }
            if (type == CELL_BRICK) {
                breakableCount++;
            }
        }

        synchronized void resetBall() {
            float platformCenterX = (platformCellX + PLATFORM_SIZE_X / 2f) * cellSize;
            ballX = platformCenterX - (BALL_SIZE * cellSize) / 2f;
            ballY = (platformCellY - BALL_SIZE) * cellSize;
            forwardX = true;
            forwardY = false;
        }

        synchronized void movePlatformLeft(int delta) {
            platformCellX = Math.max(0, platformCellX - delta);
        }

        synchronized void movePlatformRight(int delta) {
            platformCellX = Math.min(countX - PLATFORM_SIZE_X, platformCellX + delta);
        }
        @Override
        public void run() {
            synchronized (this) {
                while (!begun && running) {
                    try {
                        wait();
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
            if (!running) {
                return;
            }
            SurfaceHolder holder = ArkanoidSurfaceView.this.getHolder();
            long lastFrame = SystemClock.elapsedRealtime();
            while (running) {
                Canvas canvas = holder.lockCanvas();
                if (canvas == null) {
                    SystemClock.sleep(10);
                    continue;
                }
                long now = SystemClock.elapsedRealtime();
                int deltaTime = (int) (now - lastFrame);
                lastFrame = now;
                if (deltaTime > 250) {
                    deltaTime = 250;
                }
                try {
                    synchronized (this) {
                        int maxStep = 20;
                        int processed = 0;
                        while (processed < deltaTime) {
                            int step = Math.min(deltaTime - processed, maxStep);
                            updatePhysics(step);
                            processed += step;
                        }
                    }
                    repaint(canvas);
                } finally {
                    holder.unlockCanvasAndPost(canvas);
                }
            }
        }

        private void updatePhysics(int dt) {
            double alpha = Math.asin(dy / Math.sqrt(dx * dx + dy * dy));
            if (alpha < 0.01) {
                alpha = 0.01;
            }
            float dist = dt * speedPxPerSec / TIME_INTERVAL_MS;
            float oldX = ballX;
            float oldY = ballY;
            ballX += (forwardX ? 1f : -1f) * dist * (float) Math.cos(alpha);
            ballY += (forwardY ? 1f : -1f) * dist * (float) Math.sin(alpha);

            float ballW = BALL_SIZE * cellSize;
            float ballH = BALL_SIZE * cellSize;

            if (ballX < 0) {
                ballX = 0;
                forwardX = true;
                notifyCollision();
            } else if (ballX + ballW > gridWidth) {
                ballX = gridWidth - ballW;
                forwardX = false;
                notifyCollision();
            }
            if (ballY < 0) {
                ballY = 0;
                forwardY = true;
                notifyCollision();
            } else if (ballY + ballH > gridHeight) {
                ballY = gridHeight - ballH;
                forwardY = false;
                notifyBottomCollision();
                resetBall();
                return;
            }

            float platLeft = platformCellX * cellSize;
            float platRight = (platformCellX + PLATFORM_SIZE_X) * cellSize;
            float platTop = platformCellY * cellSize;
            float platBottom = (platformCellY + PLATFORM_SIZE_Y) * cellSize;
            if (forwardY && ballY + ballH >= platTop && ballY + ballH <= platBottom + cellSize * 2
                    && ballX + ballW > platLeft && ballX < platRight) {
                ballY = platTop - ballH;
                forwardY = false;
                float hit = (ballX + ballW / 2f - platLeft) / (platRight - platLeft);
                dx = 0.5f + hit * 2f;
                dy = 1.5f - hit * 0.8f;
                notifyCollision();
            }

            int c0 = (int) Math.floor(ballX / cellSize);
            int r0 = (int) Math.floor(ballY / cellSize);
            int c1 = (int) Math.floor((ballX + ballW - 1) / cellSize);
            int r1 = (int) Math.floor((ballY + ballH - 1) / cellSize);
            c0 = Math.max(0, c0);
            r0 = Math.max(0, r0);
            c1 = Math.min(countX - 1, c1);
            r1 = Math.min(countY - 1, r1);

            boolean hit = false;
            int hitR = -1;
            int hitC = -1;
            int hitType = 0;
            outer:
            for (int r = r0; r <= r1; r++) {
                for (int c = c0; c <= c1; c++) {
                    if (gameArray[r][c] != CELL_EMPTY) {
                        hit = true;
                        hitR = r;
                        hitC = c;
                        hitType = gameArray[r][c];
                        break outer;
                    }
                }
            }
            if (hit) {
                ballX = oldX;
                ballY = oldY;
                int brickTopRow = (hitR / BRICK_SIZE_Y) * BRICK_SIZE_Y;
                int brickLeftCol = (hitC / BRICK_SIZE_X) * BRICK_SIZE_X;
                float ballCenterX = ballX + ballW / 2f;
                float ballCenterY = ballY + ballH / 2f;
                float brickLeft = brickLeftCol * cellSize;
                float brickRight = (brickLeftCol + BRICK_SIZE_X) * cellSize;
                float brickTop = brickTopRow * cellSize;
                float brickBottom = (brickTopRow + BRICK_SIZE_Y) * cellSize;
                boolean sideHit = ballCenterX < brickLeft || ballCenterX > brickRight;
                boolean topBottomHit = ballCenterY < brickTop || ballCenterY > brickBottom;
                if (sideHit && !topBottomHit) {
                    forwardX = !forwardX;
                } else if (topBottomHit && !sideHit) {
                    forwardY = !forwardY;
                } else {
                    forwardX = !forwardX;
                    forwardY = !forwardY;
                }
                if (hitType == CELL_BRICK) {
                    int before = breakableCount;
                    for (int r = brickTopRow; r < brickTopRow + BRICK_SIZE_Y && r < countY; r++) {
                        for (int c = brickLeftCol; c < brickLeftCol + BRICK_SIZE_X && c < countX; c++) {
                            gameArray[r][c] = CELL_EMPTY;
                        }
                    }
                    breakableCount--;
                    if (before >= 4 && breakableCount < 4) {
                        notifyBrickCount(breakableCount);
                    }
                }
                notifyCollision();
            }
        }

        private synchronized void repaint(Canvas canvas) {
            if (substrate != null) {
                canvas.drawBitmap(substrate, 0, 0, paint);
            } else {
                canvas.drawColor(Color.rgb(30, 30, 36));
            }
            for (int r = 0; r < countY; r += BRICK_SIZE_Y) {
                for (int c = 0; c < countX; c += BRICK_SIZE_X) {
                    int type = gameArray[r][c];
                    if (type == CELL_EMPTY) {
                        continue;
                    }
                    paint.setColor(type == CELL_BRICK
                            ? Color.rgb(220, 70, 70)
                            : Color.rgb(120, 120, 130));
                    float left = boardOffsetX + c * cellSize + 1f;
                    float top = boardOffsetY + r * cellSize + 1f;
                    float right = boardOffsetX + (c + BRICK_SIZE_X) * cellSize - 1f;
                    float bottom = boardOffsetY + (r + BRICK_SIZE_Y) * cellSize - 1f;
                    rect.set(left, top, right, bottom);
                    canvas.drawRoundRect(rect, 3f, 3f, paint);
                }
            }
            paint.setColor(Color.rgb(60, 130, 220));
            float platLeft = boardOffsetX + platformCellX * cellSize;
            float platTop = boardOffsetY + platformCellY * cellSize;
            rect.set(platLeft, platTop,
                    platLeft + PLATFORM_SIZE_X * cellSize,
                    platTop + PLATFORM_SIZE_Y * cellSize);
            canvas.drawRoundRect(rect, 4f, 4f, paint);

            paint.setColor(Color.WHITE);
            rect.set(boardOffsetX + ballX, boardOffsetY + ballY,
                    boardOffsetX + ballX + BALL_SIZE * cellSize,
                    boardOffsetY + ballY + BALL_SIZE * cellSize);
            canvas.drawOval(rect, paint);
        }
    }
}