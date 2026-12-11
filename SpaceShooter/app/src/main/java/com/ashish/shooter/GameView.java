package com.ashish.shooter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.Random;

public class GameView extends SurfaceView implements Runnable {

    private static class Bullet { float x, y; }
    private static class Enemy { float x, y, speed, size; }
    private static class Star { float x, y, speed; }

    private Thread thread;
    private volatile boolean running = false;
    private final SurfaceHolder holder;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rnd = new Random();
    private final float density;

    private final ArrayList<Bullet> bullets = new ArrayList<>();
    private final ArrayList<Enemy> enemies = new ArrayList<>();
    private final ArrayList<Star> stars = new ArrayList<>();

    private int w = 0, h = 0;
    private volatile float touchX = -1;
    private float playerX, playerY, playerSize;
    private float fireTimer = 0, spawnTimer = 0;
    private int score = 0, lives = 3, best = 0;
    private float difficulty = 1f;
    private volatile boolean gameOver = false;
    private volatile boolean restartRequested = false;

    public GameView(Context context) {
        super(context);
        holder = getHolder();
        density = context.getResources().getDisplayMetrics().density;
    }

    // ---------- lifecycle ----------
    public void resume() {
        running = true;
        thread = new Thread(this);
        thread.start();
    }

    public void pause() {
        running = false;
        try { if (thread != null) thread.join(); } catch (InterruptedException ignored) {}
    }

    // ---------- main loop ----------
    @Override
    public void run() {
        long last = System.nanoTime();
        while (running) {
            if (!holder.getSurface().isValid()) {
                try { Thread.sleep(10); } catch (InterruptedException ignored) {}
                continue;
            }
            long now = System.nanoTime();
            float dt = (now - last) / 1_000_000_000f;
            last = now;
            if (dt > 0.05f) dt = 0.05f;

            update(dt);

            Canvas c = holder.lockCanvas();
            if (c != null) {
                try { draw(c); } finally { holder.unlockCanvasAndPost(c); }
            }
            try { Thread.sleep(8); } catch (InterruptedException ignored) {}
        }
    }

    private void init(int width, int height) {
        w = width;
        h = height;
        playerSize = 28 * density;
        playerX = w / 2f;
        playerY = h * 0.85f;
        touchX = playerX;
        stars.clear();
        for (int i = 0; i < 60; i++) {
            Star s = new Star();
            s.x = rnd.nextFloat() * w;
            s.y = rnd.nextFloat() * h;
            s.speed = (20 + rnd.nextInt(80)) * density;
            stars.add(s);
        }
    }

    private void reset() {
        bullets.clear();
        enemies.clear();
        score = 0;
        lives = 3;
        difficulty = 1f;
        playerX = w / 2f;
        touchX = playerX;
        gameOver = false;
        restartRequested = false;
    }

    // ---------- game logic ----------
    private void update(float dt) {
        if (w == 0) {
            if (getWidth() == 0) return;
            init(getWidth(), getHeight());
        }
        if (restartRequested) reset();

        // background stars
        for (Star s : stars) {
            s.y += s.speed * dt;
            if (s.y > h) { s.y = 0; s.x = rnd.nextFloat() * w; }
        }
        if (gameOver) return;

        // player follows finger smoothly
        playerX += (touchX - playerX) * Math.min(1f, 15f * dt);
        playerX = Math.max(playerSize, Math.min(w - playerSize, playerX));

        // auto-fire
        fireTimer -= dt;
        if (fireTimer <= 0) {
            fireTimer = 0.25f;
            Bullet b = new Bullet();
            b.x = playerX;
            b.y = playerY - playerSize;
            bullets.add(b);
        }

        // spawn enemies (gets harder over time)
        difficulty += dt * 0.03f;
        spawnTimer -= dt;
        if (spawnTimer <= 0) {
            spawnTimer = Math.max(0.35f, 1.0f / difficulty);
            Enemy e = new Enemy();
            e.size = (16 + rnd.nextInt(14)) * density;
            e.x = e.size + rnd.nextFloat() * (w - 2 * e.size);
            e.y = -e.size;
            e.speed = (90 + rnd.nextInt(80)) * density * Math.min(difficulty, 2.5f);
            enemies.add(e);
        }

        // move bullets
        Iterator<Bullet> bi = bullets.iterator();
        while (bi.hasNext()) {
            Bullet b = bi.next();
            b.y -= 700 * density * dt;
            if (b.y < -20) bi.remove();
        }

        // move enemies + collisions
        Iterator<Enemy> ei = enemies.iterator();
        while (ei.hasNext()) {
            Enemy e = ei.next();
            e.y += e.speed * dt;

            boolean dead = false;

            // bullet hit
            Iterator<Bullet> bj = bullets.iterator();
            while (bj.hasNext()) {
                Bullet b = bj.next();
                if (Math.abs(b.x - e.x) < e.size && Math.abs(b.y - e.y) < e.size) {
                    bj.remove();
                    dead = true;
                    score += 10;
                    break;
                }
            }

            // hit player
            if (!dead && Math.abs(e.x - playerX) < e.size + playerSize * 0.6f
                    && Math.abs(e.y - playerY) < e.size + playerSize * 0.6f) {
                dead = true;
                lives--;
            }

            // escaped the bottom
            if (!dead && e.y > h + e.size) {
                dead = true;
                lives--;
            }

            if (dead) ei.remove();
        }

        if (lives <= 0) {
            gameOver = true;
            if (score > best) best = score;
        }
    }

    // ---------- drawing ----------
    @Override
    public void draw(Canvas c) {
        c.drawColor(Color.rgb(8, 8, 28));
        if (w == 0) return;

        // stars
        paint.setColor(Color.WHITE);
        for (Star s : stars) {
            c.drawCircle(s.x, s.y, 1.2f * density, paint);
        }

        // bullets
        paint.setColor(Color.YELLOW);
        for (Bullet b : bullets) {
            c.drawRect(b.x - 2 * density, b.y - 8 * density, b.x + 2 * density, b.y + 8 * density, paint);
        }

        // enemies
        paint.setColor(Color.rgb(230, 60, 70));
        for (Enemy e : enemies) {
            Path p = new Path();
            p.moveTo(e.x, e.y + e.size);
            p.lineTo(e.x - e.size, e.y - e.size);
            p.lineTo(e.x + e.size, e.y - e.size);
            p.close();
            c.drawPath(p, paint);
        }

        // player ship
        if (!gameOver) {
            paint.setColor(Color.rgb(60, 220, 255));
            Path ship = new Path();
            ship.moveTo(playerX, playerY - playerSize);
            ship.lineTo(playerX - playerSize, playerY + playerSize);
            ship.lineTo(playerX, playerY + playerSize * 0.5f);
            ship.lineTo(playerX + playerSize, playerY + playerSize);
            ship.close();
            c.drawPath(ship, paint);
        }

        // HUD
        paint.setColor(Color.WHITE);
        paint.setTextSize(20 * density);
        paint.setTextAlign(Paint.Align.LEFT);
        c.drawText("Score: " + score, 16 * density, 36 * density, paint);
        paint.setTextAlign(Paint.Align.RIGHT);
        c.drawText("Lives: " + lives, w - 16 * density, 36 * density, paint);

        // game over screen
        if (gameOver) {
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(Color.rgb(255, 90, 90));
            paint.setTextSize(40 * density);
            c.drawText("GAME OVER", w / 2f, h * 0.4f, paint);
            paint.setColor(Color.WHITE);
            paint.setTextSize(22 * density);
            c.drawText("Score: " + score + "   Best: " + best, w / 2f, h * 0.4f + 40 * density, paint);
            c.drawText("Tap to play again", w / 2f, h * 0.4f + 80 * density, paint);
        }
    }

    // ---------- touch ----------
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN && gameOver) {
            restartRequested = true;
        }
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            touchX = event.getX();
        }
        return true;
    }
}
