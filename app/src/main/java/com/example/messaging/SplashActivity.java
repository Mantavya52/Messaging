package com.example.messaging;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.messaging.data.SmsRepository;
import com.example.messaging.databinding.ActivitySplashBinding;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.helper.SmsRoleHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Screen 1: animated, interactive splash.
 *
 * <p>Timeline (ms): logo pops in as its artwork settles (0) → rings (380) → title (550)
 * → shine (650) → tagline (700)
 * → progress fills until {@link #SPLASH_DURATION_MS}, then the content zooms out and the
 * next screen fades in.</p>
 *
 * <p>Interactions: tapping the logo bounces it, replays the shine and fires an extra ring pulse; dragging
 * anywhere moves the background orbs (parallax); tapping elsewhere skips once
 * {@link #MIN_VISIBLE_MS} has passed. When system animations are disabled the screen is
 * shown statically and advances after {@link #REDUCED_MOTION_DURATION_MS}.</p>
 */
public class SplashActivity extends BaseActivity {

    private static final long SPLASH_DURATION_MS = 2400L;
    private static final long MIN_VISIBLE_MS = 900L;
    private static final long REDUCED_MOTION_DURATION_MS = 900L;
    private static final long EXIT_DURATION_MS = 280L;
    private static final long RING_PERIOD_MS = 1600L;

    private static final PathInterpolator EMPHASIZED =
            new PathInterpolator(0.2f, 0f, 0f, 1f);

    private ActivitySplashBinding binding;
    private AppPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Animator> runningAnimators = new ArrayList<>();
    private final Runnable autoAdvance = this::startExit;

    private ValueAnimator parallaxReset;
    private Animator logoBounce;
    private Animator tapPulse;
    private Animator shine;
    private long startedAt;
    private boolean exiting;
    private boolean motionEnabled;
    private float density;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = new AppPreferences(this);
        prefs.applySavedTheme();
        prefs.applySavedLocale();

        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivitySplashBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        density = getResources().getDisplayMetrics().density;
        motionEnabled = ValueAnimator.areAnimatorsEnabled();
        startedAt = SystemClock.uptimeMillis();

        applyInsets();
        binding.tvVersion.setText(getString(R.string.app_name) + " · v" + BuildConfig.VERSION_NAME);

        warmUpCaches();
        setUpInteractions();

        if (motionEnabled) {
            prepareIntroState();
            binding.getRoot().post(this::playIntro);
            handler.postDelayed(autoAdvance, SPLASH_DURATION_MS);
        } else {
            binding.progressFill.setScaleX(1f);
            handler.postDelayed(autoAdvance, REDUCED_MOTION_DURATION_MS);
        }
    }

    // ---------------------------------------------------------------------------------
    // Setup
    // ---------------------------------------------------------------------------------

    private void applyInsets() {
        final int baseBottom = binding.bottomGroup.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootSplash, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            binding.bottomGroup.setPadding(0, 0, 0, baseBottom + bars.bottom);
            return insets;
        });
    }

    /** Warm up conversation & contact caches while the intro plays. */
    private void warmUpCaches() {
        boolean hasOverlay = Settings.canDrawOverlays(this);
        if (prefs.isLanguageSelected()
                && SmsRoleHelper.isDefaultSmsApp(this)
                && hasOverlay
                && prefs.isAfterCallPrompted()) {
            SmsRepository.preloadConversations(this);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setUpInteractions() {
        binding.logoCard.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (motionEnabled) {
                bounceLogo();
                if (tapPulse != null) tapPulse.cancel();
                tapPulse = pulseRing(binding.ringTap, 0L);
                playShine();
            }
        });

        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        binding.rootSplash.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getX();
                        downY = e.getY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (motionEnabled) applyParallax(e.getX(), e.getY(), v);
                        return true;
                    case MotionEvent.ACTION_UP:
                        resetParallax();
                        boolean isTap = Math.hypot(e.getX() - downX, e.getY() - downY) < touchSlop;
                        if (isTap) {
                            v.performClick();
                            skipIfAllowed();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        resetParallax();
                        return true;
                    default:
                        return false;
                }
            }
        });
        binding.rootSplash.setOnClickListener(v -> { /* handled in touch listener */ });
    }

    private void skipIfAllowed() {
        if (SystemClock.uptimeMillis() - startedAt >= MIN_VISIBLE_MS) {
            handler.removeCallbacks(autoAdvance);
            startExit();
        }
    }

    // ---------------------------------------------------------------------------------
    // Intro animation
    // ---------------------------------------------------------------------------------

    private void prepareIntroState() {
        binding.logoCard.setAlpha(0f);
        binding.logoCard.setScaleX(0.55f);
        binding.logoCard.setScaleY(0.55f);
        binding.logoCard.setRotation(-14f);

        binding.ivLogo.setScaleX(1.3f);
        binding.ivLogo.setScaleY(1.3f);

        binding.tvAppName.setAlpha(0f);
        binding.tvAppName.setTranslationY(dp(24));
        binding.tvTagline.setAlpha(0f);
        binding.tvTagline.setTranslationY(dp(16));

        binding.bottomGroup.setAlpha(0f);
        for (View orb : orbs()) {
            orb.setScaleX(0.6f);
            orb.setScaleY(0.6f);
        }
    }

    private void playIntro() {
        if (exiting || isFinishing()) return;

        // 1. Logo card: pop + un-rotate with a gentle overshoot.
        ObjectAnimator logoIn = ObjectAnimator.ofPropertyValuesHolder(binding.logoCard,
                PropertyValuesHolder.ofFloat(View.ALPHA, 1f),
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f),
                PropertyValuesHolder.ofFloat(View.ROTATION, 0f));
        logoIn.setDuration(620L);
        logoIn.setInterpolator(new OvershootInterpolator(1.6f));

        // 2. The artwork settles inside its (clipped) frame — a subtle zoom-out.
        ObjectAnimator artSettle = ObjectAnimator.ofPropertyValuesHolder(binding.ivLogo,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f));
        artSettle.setStartDelay(80L);
        artSettle.setDuration(900L);
        artSettle.setInterpolator(EMPHASIZED);

        // 3. Title + tagline rise into place.
        ObjectAnimator titleIn = riseIn(binding.tvAppName, 1f, 550L);
        ObjectAnimator taglineIn = riseIn(binding.tvTagline, 1f, 700L);

        ObjectAnimator bottomIn = ObjectAnimator.ofFloat(binding.bottomGroup, View.ALPHA, 1f);
        bottomIn.setStartDelay(750L);
        bottomIn.setDuration(400L);

        // 4. Progress fills for the remainder of the splash.
        long progressDelay = 800L;
        ObjectAnimator progress = ObjectAnimator.ofFloat(binding.progressFill, View.SCALE_X, 0f, 1f);
        progress.setStartDelay(progressDelay);
        progress.setDuration(SPLASH_DURATION_MS - progressDelay);
        progress.setInterpolator(EMPHASIZED);
        binding.progressFill.setPivotX(0f);

        // 5. Background orbs bloom.
        AnimatorSet orbsIn = new AnimatorSet();
        List<Animator> orbAnims = new ArrayList<>();
        for (View orb : orbs()) {
            ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(orb,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f));
            a.setDuration(1100L);
            a.setInterpolator(EMPHASIZED);
            orbAnims.add(a);
        }
        orbsIn.playTogether(orbAnims);

        AnimatorSet intro = new AnimatorSet();
        intro.playTogether(logoIn, artSettle, titleIn, taglineIn, bottomIn, progress, orbsIn);
        track(intro).start();

        // Light sweep once the logo has landed, then continuous ambient motion.
        handler.postDelayed(this::playShine, 650L);
        handler.postDelayed(this::startRingPulses, 380L);
        startOrbFloat();
    }

    private ObjectAnimator riseIn(View view, float targetAlpha, long delay) {
        ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(view,
                PropertyValuesHolder.ofFloat(View.ALPHA, targetAlpha),
                PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, 0f));
        a.setStartDelay(delay);
        a.setDuration(520L);
        a.setInterpolator(EMPHASIZED);
        return a;
    }

    /** Sweeps a diagonal highlight across the logo, left to right. */
    private void playShine() {
        if (exiting) return;
        if (shine != null) shine.cancel();
        float travel = binding.logoCard.getWidth() * 0.9f;
        ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(binding.logoShine,
                PropertyValuesHolder.ofFloat(View.TRANSLATION_X, -travel, travel),
                PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f, 1f, 0f));
        a.setDuration(750L);
        a.setInterpolator(new AccelerateDecelerateInterpolator());
        shine = a;
        a.start();
    }

    private void startRingPulses() {
        if (exiting) return;
        pulseRing(binding.ringInner, 0L).setRepeatCount(ValueAnimator.INFINITE);
        pulseRing(binding.ringOuter, RING_PERIOD_MS / 2).setRepeatCount(ValueAnimator.INFINITE);
    }

    private ObjectAnimator pulseRing(View ring, long delay) {
        ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(ring,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.9f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.9f),
                PropertyValuesHolder.ofFloat(View.ALPHA, 0.6f, 0f));
        a.setDuration(RING_PERIOD_MS);
        a.setStartDelay(delay);
        a.setInterpolator(new DecelerateInterpolator(1.6f));
        track(a).start();
        return a;
    }

    private void startOrbFloat() {
        View[] orbs = orbs();
        long[] durations = {5200L, 4100L, 4600L, 6000L};
        float[] distances = {14f, -18f, 12f, -10f};
        for (int i = 0; i < orbs.length; i++) {
            // Float offset and parallax offset are stored separately and summed, so the
            // ambient drift and the finger-driven parallax never fight over translationY.
            final View orb = orbs[i];
            final float distance = dp(distances[i]);
            ValueAnimator drift = ValueAnimator.ofFloat(-1f, 1f);
            drift.setDuration(durations[i]);
            drift.setRepeatMode(ValueAnimator.REVERSE);
            drift.setRepeatCount(ValueAnimator.INFINITE);
            drift.setInterpolator(new AccelerateDecelerateInterpolator());
            drift.addUpdateListener(anim -> {
                orb.setTag(R.id.tag_splash_float_y, (float) anim.getAnimatedValue() * distance);
                syncOrbTranslation(orb);
            });
            track(drift).start();
        }
    }

    // ---------------------------------------------------------------------------------
    // Interactions
    // ---------------------------------------------------------------------------------

    private void bounceLogo() {
        View card = binding.logoCard;
        if (logoBounce != null) logoBounce.cancel();
        AnimatorSet squash = new AnimatorSet();
        ObjectAnimator down = ObjectAnimator.ofPropertyValuesHolder(card,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1.08f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.9f));
        down.setDuration(110L);
        down.setInterpolator(new DecelerateInterpolator());
        ObjectAnimator up = ObjectAnimator.ofPropertyValuesHolder(card,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f),
                PropertyValuesHolder.ofFloat(View.ROTATION, 0f, 6f, -4f, 0f));
        up.setDuration(520L);
        up.setInterpolator(new OvershootInterpolator(3f));
        squash.playSequentially(down, up);
        logoBounce = squash;
        squash.start();
    }

    /** Moves each orb opposite to the finger, scaled by its size, for a depth effect. */
    private void applyParallax(float x, float y, View root) {
        float nx = (x / root.getWidth()) - 0.5f;   // -0.5 .. 0.5
        float ny = (y / root.getHeight()) - 0.5f;
        View[] orbs = orbs();
        float[] depth = {48f, 28f, 22f, 56f};
        if (parallaxReset != null) parallaxReset.cancel();
        for (int i = 0; i < orbs.length; i++) {
            orbs[i].setTag(R.id.tag_splash_parallax_x, -nx * dp(depth[i]));
            orbs[i].setTag(R.id.tag_splash_parallax_y, -ny * dp(depth[i]));
            syncOrbTranslation(orbs[i]);
        }
        // The content leans slightly toward the finger.
        binding.contentGroup.animate().cancel();
        binding.contentGroup.setTranslationX(nx * dp(12));
        binding.contentGroup.setTranslationY(ny * dp(12));
    }

    private void resetParallax() {
        if (!motionEnabled) return;
        final View[] orbs = orbs();
        final float[][] start = new float[orbs.length][2];
        for (int i = 0; i < orbs.length; i++) {
            start[i][0] = tagFloat(orbs[i], R.id.tag_splash_parallax_x);
            start[i][1] = tagFloat(orbs[i], R.id.tag_splash_parallax_y);
        }
        if (parallaxReset != null) parallaxReset.cancel();
        parallaxReset = ValueAnimator.ofFloat(1f, 0f);
        parallaxReset.setDuration(500L);
        parallaxReset.setInterpolator(EMPHASIZED);
        parallaxReset.addUpdateListener(anim -> {
            float f = (float) anim.getAnimatedValue();
            for (int i = 0; i < orbs.length; i++) {
                orbs[i].setTag(R.id.tag_splash_parallax_x, start[i][0] * f);
                orbs[i].setTag(R.id.tag_splash_parallax_y, start[i][1] * f);
                syncOrbTranslation(orbs[i]);
            }
        });
        track(parallaxReset).start();
        binding.contentGroup.animate().translationX(0f).translationY(0f)
                .setDuration(500L).setInterpolator(EMPHASIZED).start();
    }

    private void syncOrbTranslation(View orb) {
        orb.setTranslationX(tagFloat(orb, R.id.tag_splash_parallax_x));
        orb.setTranslationY(tagFloat(orb, R.id.tag_splash_parallax_y)
                + tagFloat(orb, R.id.tag_splash_float_y));
    }

    private static float tagFloat(View view, int key) {
        Object t = view.getTag(key);
        return t instanceof Float ? (Float) t : 0f;
    }

    // ---------------------------------------------------------------------------------
    // Exit + routing
    // ---------------------------------------------------------------------------------

    private void startExit() {
        if (exiting || isFinishing() || isDestroyed()) return;
        exiting = true;
        binding.logoCard.setClickable(false);

        if (!motionEnabled) {
            navigateNext();
            return;
        }

        ObjectAnimator content = ObjectAnimator.ofPropertyValuesHolder(binding.contentGroup,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1.12f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.12f),
                PropertyValuesHolder.ofFloat(View.ALPHA, 0f));
        ObjectAnimator bottom = ObjectAnimator.ofFloat(binding.bottomGroup, View.ALPHA, 0f);
        AnimatorSet exit = new AnimatorSet();
        exit.playTogether(content, bottom);
        exit.setDuration(EXIT_DURATION_MS);
        exit.setInterpolator(new AccelerateInterpolator(1.4f));
        exit.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                navigateNext();
            }
        });
        track(exit).start();
    }

    private void navigateNext() {
        if (isFinishing() || isDestroyed()) return;
        Class<?> nextScreen;
        if (!prefs.isLanguageSelected()) {
            nextScreen = LanguageActivity.class;
        } else if (!SmsRoleHelper.isDefaultSmsApp(this)) {
            nextScreen = PermissionActivity.class;
        } else if (!prefs.isAfterCallPrompted() || !Settings.canDrawOverlays(this)) {
            nextScreen = AfterCallPermissionActivity.class;
        } else {
            nextScreen = MainActivity.class;
        }
        startActivity(new Intent(this, nextScreen));
        applyFadeTransition();
        finish();
    }

    @SuppressWarnings("deprecation")
    private void applyFadeTransition() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN,
                    android.R.anim.fade_in, android.R.anim.fade_out);
        } else {
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        }
    }

    // ---------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------

    private View[] orbs() {
        return new View[]{binding.orbTopStart, binding.orbTopEnd,
                binding.orbBottomStart, binding.orbBottomEnd};
    }

    private <T extends Animator> T track(T animator) {
        runningAnimators.add(animator);
        return animator;
    }

    private float dp(float value) {
        return value * density;
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (logoBounce != null) logoBounce.cancel();
        if (tapPulse != null) tapPulse.cancel();
        if (shine != null) shine.cancel();
        for (Animator a : runningAnimators) {
            a.removeAllListeners();
            a.cancel();
        }
        runningAnimators.clear();
        super.onDestroy();
    }
}
