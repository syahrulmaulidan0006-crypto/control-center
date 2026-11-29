package com.example.controlcenter;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.provider.AlarmClock;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Isi kartu hitung mundur dan rekaman layar. */
class ActionFace extends Face {
    private static final int RED = 0xFFFF453A, AMBER = 0xFFFFB43C;
    private final Island island;
    private final boolean recording;
    private final TextView clock;
    private final LinearLayout head, buttons;

    ActionFace(Context context, float unit, Island island, boolean recording) {
        super(context, unit);
        this.island = island;
        this.recording = recording;
        head = new LinearLayout(context);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(context);
        icon.setImageResource(recording ? R.drawable.ic_record : R.drawable.ic_hourglass);
        icon.setColorFilter(recording ? RED : AMBER);
        head.addView(icon, new LinearLayout.LayoutParams(px(36), px(36)));
        TextView name = text(recording ? "Merekam layar" : "Hitung mundur", 15, 0xCCFFFFFF, false);
        name.setPadding(px(12), 0, 0, 0);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        clock = text(recording ? recorded() : island.clock(), 36, recording ? RED : AMBER, false);
        head.addView(clock);
        place(head, 24, 14, 342, 48);

        buttons = new LinearLayout(context);
        if (recording) {
            add("Berhenti", () -> {
                RecordService.stop();
                island.closeCard();
            });
        } else {
            add("Buka jam", () -> {
                try {
                    getContext().startActivity(new Intent(AlarmClock.ACTION_SHOW_TIMERS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception ignored) { }
                island.closeCard();
            });
            // Hanya menyembunyikan kapsul; pengatur waktunya ada di aplikasi Jam.
            add("Sembunyikan", island::hideTimer);
        }
        place(buttons, 18, 68, 354, 44);
        time(0, -1);
    }

    private void add(String label, Runnable click) {
        TextView t = text(label, 14, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(CapGlass.bubble(u, island.liquid()));
        t.setOnClickListener(v -> {
            Haptic.click(getContext());
            click.run();
        });
        Motion.press(t);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
        p.setMargins(px(4), 0, px(4), 0);
        buttons.addView(t, p);
    }

    @Override boolean live() { return true; }

    @Override void time(float t, float c) {
        super.time(t, c);
        clock.setText(recording ? recorded() : island.clock());
        head.setAlpha(seen(0.55f));
        head.setTranslationY(lift(0.55f) * u);
        buttons.setAlpha(seen(0.75f));
        buttons.setTranslationY(lift(0.75f) * u);
        buttons.setVisibility(seen(0.75f) <= 0 ? INVISIBLE : VISIBLE);
    }

    /** Waktu rekaman berjalan, untuk kapsul kecil dan kartu. */
    static String recorded() {
        return MusicFace.clock(Math.max(0, SystemClock.elapsedRealtime() - RecordService.since));
    }
}
