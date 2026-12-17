package io.github.breezewind.mori;

import android.animation.ObjectAnimator;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.io.InputStream;

final class PetPortrait extends LinearLayout {
    enum Mood {
        IDLE("陪着你", 0), LISTENING("正在听", -5),
        THINKING("想一想…", -2), SPEAKING("正在说话", -4);

        final String label;
        final int lift;

        Mood(String label, int lift) {
            this.label = label;
            this.lift = lift;
        }
    }

    private final ImageView portrait;
    private final TextView status;
    private ObjectAnimator motion;
    private Mood mood = Mood.IDLE;

    PetPortrait(MainActivity host) {
        super(host);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xffe6ddf8, 0xffecf7fa});
        background.setCornerRadius(host.dp(24));
        setBackground(background);
        setPadding(host.dp(12), host.dp(10), host.dp(12), host.dp(12));

        portrait = new ImageView(host);
        try (InputStream art = host.getAssets().open("mori.webp")) {
            portrait.setImageDrawable(Drawable.createFromStream(art, null));
        } catch (IOException ignored) { }
        portrait.setScaleType(ImageView.ScaleType.FIT_CENTER);
        portrait.setContentDescription("大肥鱼，点一下打招呼");
        addView(portrait, new LayoutParams(-1, host.dp(172)));
        status = new TextView(host);
        status.setTextColor(0xff564270);
        status.setTextSize(14);
        status.setText(mood.label);
        addView(status);
        portrait.setOnClickListener(view -> {
            if (mood == Mood.IDLE) {
                status.setText("嗨，我在。");
                animatePortrait(-host.dp(7), true);
            }
        });
    }

    void show(Mood next) {
        if (next == mood) return;
        mood = next;
        status.setText(next.label);
        animatePortrait(next.lift * getResources().getDisplayMetrics().density, next == Mood.SPEAKING);
    }

    private void animatePortrait(float lift, boolean returnToRest) {
        if (motion != null) motion.cancel();
        motion = returnToRest
            ? ObjectAnimator.ofFloat(portrait, "translationY", portrait.getTranslationY(), lift, 0f)
            : ObjectAnimator.ofFloat(portrait, "translationY", portrait.getTranslationY(), lift);
        motion.setDuration(returnToRest ? 540 : 280);
        motion.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (motion != null) motion.cancel();
        super.onDetachedFromWindow();
    }
}
