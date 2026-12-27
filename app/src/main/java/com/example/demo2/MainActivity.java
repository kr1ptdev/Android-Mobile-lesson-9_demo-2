package com.example.demo2;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;

public class MainActivity extends AppCompatActivity
        implements ArkanoidSurfaceView.OnGameEventListener, View.OnTouchListener {

    private ArkanoidSurfaceView gameView;
    private int lives = 5;
    private float lastX;
    private boolean isTouched;
    private MenuItem livesItem;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        gameView = findViewById(R.id.gameView);
        gameView.addGameEventListener(this);
        gameView.setOnTouchListener(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        gameView.setOnTouchListener(null);
        gameView.stopThread();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        livesItem = menu.findItem(R.id.action_lives);
        if (livesItem != null) {
            livesItem.setTitle(getString(R.string.lives_format, lives));
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_lives) {
            gameView.newGame();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onBrickCountEvent(int brickCount) {
        if (brickCount < 4) {
            lives++;
            invalidateOptionsMenu();
            gameView.newGame();
        }
    }

    @Override
    public void onBottomCollision() {
        lives--;
        if (lives <= 0) {
            lives = 5;
            gameView.newGame();
        } else {
            gameView.resetBall();
        }
        invalidateOptionsMenu();
    }

    @Override
    public void onCollision() {
    }

    @Override
    public boolean onTouch(View v, MotionEvent event) {
        int action = event.getAction();
        if (action == MotionEvent.ACTION_DOWN) {
            lastX = event.getX();
            isTouched = true;
        } else if (action == MotionEvent.ACTION_MOVE) {
            float dx = event.getX() - lastX;
            if (dx < -4f) {
                gameView.movePlatformLeftByPixels(-dx);
                lastX = event.getX();
            } else if (dx > 4f) {
                gameView.movePlatformRightByPixels(dx);
                lastX = event.getX();
            }
        } else if (action == MotionEvent.ACTION_UP) {
            isTouched = false;
        }
        return true;
    }
}