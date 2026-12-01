package com.example.controlcenter;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Bundle;
import android.view.View;

/** Hanya untuk uji emulator: latar berwarna dan tajam, agar efek kaca terlihat. */
public class TestWall extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(new Wall(this));
        if (getIntent().getBooleanExtra("imersif", false)) {
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    private static class Wall extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Wall(Context c) { super(c); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setShader(new LinearGradient(0, 0, w * 0.4f, h, new int[]{0xFF0A2A5E, 0xFF14607A,
                    0xFF123A6B, 0xFF0A1230}, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            blob(c, w * 0.12f, h * 0.16f, w * 0.75f, 0xE6FFB057);
            blob(c, w * 0.98f, h * 0.34f, w * 0.80f, 0xE61FD9C4);
            blob(c, w * 0.08f, h * 0.70f, w * 0.85f, 0xD92F7DFF);
            blob(c, w * 0.86f, h * 0.86f, w * 0.60f, 0xCCFF6F7D);
        }

        private void blob(Canvas c, float x, float y, float r, int color) {
            p.setShader(new android.graphics.RadialGradient(x, y, r, color,
                    color & 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, r, p);
        }
    }
}
