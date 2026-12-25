package com.example.messaging;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.messaging.adapter.LanguageAdapter;
import com.example.messaging.databinding.ActivityLanguageBinding;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.helper.SmsRoleHelper;
import com.example.messaging.model.LanguageItem;

import java.util.Arrays;
import java.util.List;

/**
 * Screen 2: LanguageActivity (Figma node 1:519 - Language_sc).
 */
public class LanguageActivity extends BaseActivity {

    public static final String EXTRA_FROM_SETTINGS = "extra_from_settings";

    private ActivityLanguageBinding binding;
    private LanguageAdapter languageAdapter;
    private AppPreferences prefs;
    private boolean fromSettings;

    private final Handler animationHandler = new Handler(Looper.getMainLooper());
    private AnimatorSet handTapAnimatorSet;
    private ObjectAnimator tooltipBounceAnimator;
    private boolean handGuideActive;
    private final Runnable repeatHandTapRunnable = this::playHandTapCycle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        fromSettings = getIntent().getBooleanExtra(EXTRA_FROM_SETTINGS, false);

        binding = ActivityLanguageBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        setupLanguageList();
        setupDoneAction();
    }

    @Override
    protected void onDestroy() {
        hideHandGuide();
        if (tooltipBounceAnimator != null) {
            tooltipBounceAnimator.cancel();
            tooltipBounceAnimator = null;
        }
        animationHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void setupLanguageList() {
        List<LanguageItem> languages = createLanguageList();
        int initialSelection = RecyclerView.NO_POSITION;
        String savedCode = prefs.getLanguageCode();
        if (savedCode != null) {
            for (int i = 0; i < languages.size(); i++) {
                if (savedCode.equals(languages.get(i).getCode())) {
                    initialSelection = i;
                    break;
                }
            }
        }

        if (initialSelection != RecyclerView.NO_POSITION) {
            binding.btnDoneContainer.setVisibility(View.VISIBLE);
        }

        languageAdapter = new LanguageAdapter(languages, initialSelection, (item, position) -> {
            hideHandGuide();
            binding.btnDoneContainer.setVisibility(View.VISIBLE);
            showTapToContinueTooltip();
        });
        binding.rvLanguages.setLayoutManager(new LinearLayoutManager(this));
        binding.rvLanguages.setHasFixedSize(true);
        binding.rvLanguages.setAdapter(languageAdapter);
        binding.rvLanguages.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (handGuideActive) {
                    binding.handGuideContainer.setTranslationY(
                            -recyclerView.computeVerticalScrollOffset()
                    );
                }
            }
        });

        if (!fromSettings && initialSelection == RecyclerView.NO_POSITION) {
            showHandGuide();
        }
    }

    private void showHandGuide() {
        handGuideActive = true;
        binding.handGuideContainer.setVisibility(View.VISIBLE);
        binding.handGuideContainer.setTranslationY(0f);
        binding.ivHandTap.post(() -> {
            if (binding != null) {
                binding.ivHandTap.setPivotX(binding.ivHandTap.getWidth() * 0.375f);
                binding.ivHandTap.setPivotY(binding.ivHandTap.getHeight() * 0.1f);
            }
        });
        binding.viewTapRipple.setScaleX(0.45f);
        binding.viewTapRipple.setScaleY(0.45f);
        binding.viewTapRipple.setAlpha(0f);
        animationHandler.removeCallbacks(repeatHandTapRunnable);
        animationHandler.post(repeatHandTapRunnable);
    }

    private void playHandTapCycle() {
        if (!handGuideActive || binding == null || isFinishing() || isDestroyed()) {
            return;
        }
        if (handTapAnimatorSet != null) {
            handTapAnimatorSet.cancel();
        }

        // Press down animation
        ObjectAnimator handScaleXDown = ObjectAnimator.ofFloat(binding.ivHandTap, View.SCALE_X, 1f, 0.88f);
        ObjectAnimator handScaleYDown = ObjectAnimator.ofFloat(binding.ivHandTap, View.SCALE_Y, 1f, 0.88f);
        ObjectAnimator handMoveYDown = ObjectAnimator.ofFloat(binding.ivHandTap, View.TRANSLATION_Y, 0f, -3f);
        handScaleXDown.setDuration(220);
        handScaleYDown.setDuration(220);
        handMoveYDown.setDuration(220);

        // Release up animation
        ObjectAnimator handScaleXUp = ObjectAnimator.ofFloat(binding.ivHandTap, View.SCALE_X, 0.88f, 1f);
        ObjectAnimator handScaleYUp = ObjectAnimator.ofFloat(binding.ivHandTap, View.SCALE_Y, 0.88f, 1f);
        ObjectAnimator handMoveYUp = ObjectAnimator.ofFloat(binding.ivHandTap, View.TRANSLATION_Y, -3f, 0f);
        handScaleXUp.setDuration(260);
        handScaleYUp.setDuration(260);
        handMoveYUp.setDuration(260);
        handScaleXUp.setStartDelay(220);
        handScaleYUp.setStartDelay(220);
        handMoveYUp.setStartDelay(220);

        // Blue ripple expanding at fingertip
        ObjectAnimator rippleScaleX = ObjectAnimator.ofFloat(binding.viewTapRipple, View.SCALE_X, 0.45f, 1.85f);
        ObjectAnimator rippleScaleY = ObjectAnimator.ofFloat(binding.viewTapRipple, View.SCALE_Y, 0.45f, 1.85f);
        ObjectAnimator rippleAlpha = ObjectAnimator.ofFloat(binding.viewTapRipple, View.ALPHA, 0.9f, 0f);
        rippleScaleX.setDuration(600);
        rippleScaleY.setDuration(600);
        rippleAlpha.setDuration(600);
        rippleScaleX.setStartDelay(120);
        rippleScaleY.setStartDelay(120);
        rippleAlpha.setStartDelay(120);
        rippleScaleX.setInterpolator(new DecelerateInterpolator());
        rippleScaleY.setInterpolator(new DecelerateInterpolator());
        rippleAlpha.setInterpolator(new DecelerateInterpolator());

        handTapAnimatorSet = new AnimatorSet();
        handTapAnimatorSet.playTogether(
                handScaleXDown, handScaleYDown, handMoveYDown,
                handScaleXUp, handScaleYUp, handMoveYUp,
                rippleScaleX, rippleScaleY, rippleAlpha
        );
        handTapAnimatorSet.setInterpolator(new AccelerateDecelerateInterpolator());
        handTapAnimatorSet.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (!cancelled && handGuideActive && !isFinishing() && !isDestroyed()) {
                    animationHandler.postDelayed(repeatHandTapRunnable, 350);
                }
            }
        });
        handTapAnimatorSet.start();
    }

    private void hideHandGuide() {
        handGuideActive = false;
        animationHandler.removeCallbacks(repeatHandTapRunnable);
        if (handTapAnimatorSet != null) {
            handTapAnimatorSet.cancel();
            handTapAnimatorSet = null;
        }
        if (binding != null) {
            binding.handGuideContainer.setVisibility(View.GONE);
        }
    }

    private void showTapToContinueTooltip() {
        if (binding.tooltipTapToContinue.getVisibility() == View.VISIBLE) {
            return;
        }
        float offsetPx = 6f * getResources().getDisplayMetrics().density;
        binding.tooltipTapToContinue.setAlpha(0f);
        binding.tooltipTapToContinue.setTranslationY(-offsetPx);
        binding.tooltipTapToContinue.setVisibility(View.VISIBLE);
        binding.tooltipTapToContinue.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(250)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    if (isFinishing() || isDestroyed()
                            || binding.tooltipTapToContinue.getVisibility() != View.VISIBLE) {
                        return;
                    }
                    float bouncePx = 4f * getResources().getDisplayMetrics().density;
                    tooltipBounceAnimator = ObjectAnimator.ofFloat(
                            binding.tooltipTapToContinue,
                            View.TRANSLATION_Y,
                            0f,
                            bouncePx
                    );
                    tooltipBounceAnimator.setDuration(650);
                    tooltipBounceAnimator.setRepeatMode(ValueAnimator.REVERSE);
                    tooltipBounceAnimator.setRepeatCount(ValueAnimator.INFINITE);
                    tooltipBounceAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
                    tooltipBounceAnimator.start();
                })
                .start();
    }

    private void setupDoneAction() {
        binding.btnDoneContainer.setOnClickListener(v -> {
            if (!languageAdapter.hasSelection()) {
                return;
            }
            LanguageItem selected = languageAdapter.getSelectedItem();
            prefs.setLanguageCode(selected.getCode());
            prefs.applySavedLocale();

            if (fromSettings) {
                finish();
                return;
            }

            Class<?> nextScreen;
            if (!SmsRoleHelper.isDefaultSmsApp(this)) {
                nextScreen = PermissionActivity.class;
            } else if (!prefs.isAfterCallPrompted()
                    || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this))) {
                nextScreen = AfterCallPermissionActivity.class;
            } else {
                nextScreen = MainActivity.class;
            }
            startActivity(new Intent(LanguageActivity.this, nextScreen));
            finish();
        });
    }

    private List<LanguageItem> createLanguageList() {
        return Arrays.asList(
                new LanguageItem("en", "English", R.drawable.flag_en),
                new LanguageItem("hi", "हिंदी", R.drawable.flag_hi),
                new LanguageItem("ru", "Русский", R.drawable.flag_ru),
                new LanguageItem("es", "Española", R.drawable.flag_es),
                new LanguageItem("fr", "Français", R.drawable.flag_fr),
                new LanguageItem("de", "Deutsch", R.drawable.flag_de),
                new LanguageItem("in", "Indonesia", R.drawable.flag_in),
                new LanguageItem("ja", "日本語", R.drawable.flag_ja),
                new LanguageItem("zh", "中国人", R.drawable.flag_zh),
                new LanguageItem("ko", "한국인", R.drawable.flag_ko),
                new LanguageItem("vi", "Việt Nam", R.drawable.flag_vi),
                new LanguageItem("pt", "Português", R.drawable.flag_pt),
                new LanguageItem("ar", "عربي", R.drawable.flag_ar),
                new LanguageItem("tr", "Türkçe", R.drawable.flag_tr),
                new LanguageItem("pl", "Polski", R.drawable.flag_pl),
                new LanguageItem("it", "Italiana", R.drawable.flag_it),
                new LanguageItem("fil", "Filipino", R.drawable.flag_fil),
                new LanguageItem("uk", "українська", R.drawable.flag_uk),
                new LanguageItem("th", "ไทย", R.drawable.flag_th),
                new LanguageItem("af", "Afrikaans", R.drawable.flag_af),
                new LanguageItem("bn", "বাংলা", R.drawable.flag_bn)
        );
    }
}
