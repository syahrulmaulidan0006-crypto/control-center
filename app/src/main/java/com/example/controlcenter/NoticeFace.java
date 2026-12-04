package com.example.controlcenter;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.service.notification.StatusBarNotification;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Isi kartu notifikasi: pengirim, pesan, tombol tandai dibaca, dan kolom balas. */
class NoticeFace extends Face {
    private final Island island;
    private final StatusBarNotification note;
    private final LinearLayout head, actions;
    private boolean sent;
    private final boolean ios;

    NoticeFace(Context context, float unit, Island island, StatusBarNotification note) {
        super(context, unit);
        this.island = island;
        this.note = note;
        ios = Prefs.of(context).getInt(Item.STYLE, 0) == 1;
        setContentDescription("Notifikasi dari " + Notes.app(context, note.getPackageName()));

        head = new LinearLayout(context);
        head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout picture = new FrameLayout(context);
        picture.setClipChildren(false);
        Drawable photo = Notes.photo(context, note);
        ImageView face = new ImageView(context);
        face.setScaleType(ImageView.ScaleType.CENTER_CROP);
        face.setImageDrawable(photo != null ? photo : Notes.icon(context, note));
        face.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                if (ios) o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v.getWidth() * 0.23f);
                else o.setOval(0, 0, v.getWidth(), v.getHeight());
            }
        });
        face.setClipToOutline(true);
        picture.addView(face, new LayoutParams(px(46), px(46)));
        if (photo != null) {
            ImageView badge = new ImageView(context);
            badge.setImageDrawable(Notes.icon(context, note));
            LayoutParams p = new LayoutParams(px(20), px(20));
            p.leftMargin = px(29);
            p.topMargin = px(29);
            picture.addView(badge, p);
        }
        head.addView(picture, new LinearLayout.LayoutParams(px(46), px(49)));

        LinearLayout words = new LinearLayout(context);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(px(12), 0, 0, 0);
        LinearLayout first = new LinearLayout(context);
        String name = Notes.title(note);
        first.addView(text(name.isEmpty() ? Notes.app(context, note.getPackageName()) : name, 18,
                0xFFFFFFFF, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView age = text(Notes.age(note.getPostTime()), 12, ios ? 0x99FFFFFF : 0xE6FFFFFF, false);
        age.setPadding(px(8), 0, 0, 0);
        first.addView(age);
        words.addView(first);
        TextView body = text(Notes.body(context, note), 15, 0xFFFFFFFF, false);
        body.setPadding(0, px(3), 0, 0);
        words.addView(body);
        head.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        place(head, 18, 13, 354, 52);

        actions = new LinearLayout(context);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        ImageView read = button(R.drawable.ic_check, "Tandai dibaca", 12);
        read.setBackground(chip());
        read.setOnClickListener(v -> {
            Haptic.click(getContext());
            if (!Notes.send(getContext(), Notes.readAction(note) == null ? null
                    : Notes.readAction(note).actionIntent, null)) {
                MusicListener.dismiss(note.getKey());
            }
            island.closeCard();
        });
        actions.addView(read, new LinearLayout.LayoutParams(px(44), px(44)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, px(44), 1);
        p.leftMargin = px(10);
        boolean answer = Notes.replyAction(note) != null
                && !Prefs.is(context, "hideContent", false);
        actions.addView(answer ? reply() : opener(), p);
        place(actions, 18, 72, 354, 44);
        time(0, -1);
    }

    /** Latar tombol dan kolom balas: abu-abu gelap ala iOS, atau kaca S Center. */
    private Drawable chip() {
        if (!ios) return CapGlass.bubble(u, island.liquid());
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(0xFF2C2C2E);
        d.setCornerRadius(px(22));
        return d;
    }

    private ImageView button(int icon, String label, float inset) {
        ImageView b = new ImageView(getContext());
        b.setImageResource(icon);
        b.setColorFilter(0xFFFFFFFF);
        b.setContentDescription(label);
        b.setPadding(px(inset), px(inset), px(inset), px(inset));
        Motion.press(b);
        return b;
    }

    private View opener() {
        TextView t = text("Buka " + Notes.app(getContext(), note.getPackageName()), 14,
                0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(16), 0, px(16), 0);
        t.setBackground(chip());
        t.setOnClickListener(v -> tapped());
        Motion.press(t);
        return t;
    }

    private View reply() {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(18), 0, px(3), 0);
        row.setBackground(chip());
        EditText field = new EditText(getContext());
        field.setHint("Balas pesan...");
        field.setHintTextColor(0xC0FFFFFF);
        field.setTextColor(0xFFFFFFFF);
        field.setTextSize(TypedValue.COMPLEX_UNIT_PX, 14 * u);
        field.setBackground(null);
        field.setPadding(0, 0, 0, 0);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        Runnable send = () -> {
            String message = field.getText().toString().trim();
            // Satu balasan saja walau tombol kirim diketuk berkali-kali.
            if (sent) return;
            if (message.isEmpty()) {
                field.requestFocus();
                return;
            }
            Haptic.click(getContext());
            sent = Notes.reply(getContext(), Notes.replyAction(note), message);
            if (sent) island.closeCard();
            else field.setError("Gagal terkirim");
        };
        field.setOnEditorActionListener((v, id, event) -> {
            // Tombol Enter fisik memanggil ini saat ditekan dan saat dilepas.
            if (event == null || event.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                send.run();
            }
            return true;
        });
        // Keyboard baru boleh muncul setelah kolomnya disentuh.
        field.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                island.keyboard();
                v.postDelayed(() -> {
                    v.requestFocus();
                    getContext().getSystemService(InputMethodManager.class).showSoftInput(v, 0);
                }, 150);
            }
            return false;
        });
        row.addView(field, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView go = button(R.drawable.ic_send, "Kirim balasan", 10);
        android.graphics.drawable.GradientDrawable blue =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                        new int[]{0xFF35B6FF, 0xFF0A62D8});
        blue.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        go.setBackground(blue);
        go.setOnClickListener(v -> {
            if (field.getText().toString().trim().isEmpty()) {
                island.keyboard();
                field.postDelayed(() -> {
                    field.requestFocus();
                    getContext().getSystemService(InputMethodManager.class)
                            .showSoftInput(field, 0);
                }, 150);
            } else {
                send.run();
            }
        });
        row.addView(go, new LinearLayout.LayoutParams(px(38), px(38)));
        return row;
    }

    @Override boolean tapped() {
        Notes.open(getContext(), note);
        island.closeCard();
        return true;
    }

    @Override void time(float t, float c) {
        super.time(t, c);
        enter(head, style == 0 || style == 6 ? 1.45f : 1.26f);
        enter(actions, style == 0 || style == 6 ? 1.65f : 1.42f);
    }
}
