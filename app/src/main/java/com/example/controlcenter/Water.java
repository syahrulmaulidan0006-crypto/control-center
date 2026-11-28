package com.example.controlcenter;

import android.graphics.Path;

/** Hitungan gerak air: pegas, goyangan, dan leher tetesan yang menyambung dua bulatan. */
final class Water {
    static float clamp(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    static float mix(float a, float b, float u) { return a + (b - a) * u; }

    /** Peralihan halus 0 ke 1 selagi t bergerak dari a ke b. */
    static float smooth(float a, float b, float t) {
        float u = clamp((t - a) / (b - a));
        return u * u * (3 - 2 * u);
    }

    /** Pegas dari 0 menuju 1 dengan sedikit melewati sasaran. */
    static float spring(float t, float damp, float speed) {
        if (t <= 0) return 0;
        return 1 - (float) (Math.exp(-damp * t)
                * (Math.cos(speed * t) + damp / speed * Math.sin(speed * t)));
    }

    static float spring(float t) { return spring(t, 5f, 7f); }

    /** Goyangan permukaan air setelah benturan. */
    static float wobble(float t) {
        return t < 0 ? 0 : (float) (Math.exp(-3.6 * t) * Math.sin(13 * t));
    }

    /** Menyambung dua lingkaran dengan leher cekung; tidak digambar bila sudah terlalu jauh. */
    static void neck(Path path, float x1, float y1, float r1, float x2, float y2, float r2) {
        float dx = x2 - x1, dy = y2 - y1;
        float far = (float) Math.hypot(dx, dy);
        float reach = (r1 + r2) * 2.2f;
        if (r1 < 1 || r2 < 1 || far >= reach || far <= Math.abs(r1 - r2)) return;
        // Makin jauh, lehernya makin tipis.
        float waist = Math.min(r1, r2) * clamp(1.15f - far / reach);
        float nx = -dy / far, ny = dx / far;
        float mx = (x1 + x2) / 2, my = (y1 + y2) / 2;
        float a = r1 * 0.85f, b = r2 * 0.85f;
        path.moveTo(x1 + nx * a, y1 + ny * a);
        path.quadTo(mx + nx * waist * 0.5f, my + ny * waist * 0.5f, x2 + nx * b, y2 + ny * b);
        path.lineTo(x2 - nx * b, y2 - ny * b);
        path.quadTo(mx - nx * waist * 0.5f, my - ny * waist * 0.5f, x1 - nx * a, y1 - ny * a);
        path.close();
    }
}
