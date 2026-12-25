package com.example.messaging.helper;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Layout;
import android.text.Selection;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.URLSpan;
import android.text.util.Linkify;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.messaging.BuildConfig;
import com.example.messaging.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * Checks tapped chat URLs for potential harm using Google Web Risk API v1
 * (commercial-safe, when BuildConfig.WEB_RISK_API_KEY is configured) with
 * offline heuristic fallback.
 * Also handles safe linkification inside message bubble TextViews.
 */
public final class LinkSafetyChecker {

    public enum RiskLevel {
        SAFE,
        HARMFUL
    }

    public static final class CheckResult {
        @NonNull
        public final RiskLevel riskLevel;
        @NonNull
        public final String normalizedUrl;
        @Nullable
        public final String reason;

        CheckResult(@NonNull RiskLevel riskLevel, @NonNull String normalizedUrl, @Nullable String reason) {
            this.riskLevel = riskLevel;
            this.normalizedUrl = normalizedUrl;
            this.reason = reason;
        }
    }

    public interface Callback {
        void onResult(@NonNull CheckResult result);
    }

    public interface OnLinkClickListener {
        void onLinkClick(@NonNull String url);
    }

    private static final String WEB_RISK_ENDPOINT =
            "https://webrisk.googleapis.com/v1/uris:search";
    private static final int TIMEOUT_MS = 4000;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final Map<String, CheckResult> CACHE = new ConcurrentHashMap<>();

    private static final Pattern IPV4_PATTERN =
            Pattern.compile("^(\\d{1,3}\\.){3}\\d{1,3}$");

    private static final Set<String> SUSPICIOUS_TLDS = new HashSet<>(Arrays.asList(
            ".tk", ".ml", ".ga", ".cf", ".gq", ".xyz", ".top", ".zip", ".mov",
            ".click", ".loan", ".work", ".men", ".ru", ".buzz", ".rest"
    ));

    private static final Set<String> URL_SHORTENERS = new HashSet<>(Arrays.asList(
            "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd",
            "buff.ly", "rebrand.ly", "cutt.ly", "rb.gy", "shorturl.at", "tiny.cc"
    ));

    private static final Set<String> DANGEROUS_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".apk", ".exe", ".msi", ".bat", ".cmd", ".scr", ".vbs", ".jar", ".dmg"
    ));

    private static final Set<String> PHISHING_KEYWORDS = new HashSet<>(Arrays.asList(
            "login", "signin", "verify", "verification", "kyc", "otp", "bank",
            "wallet", "password", "reset", "suspend", "blocked", "urgent",
            "reward", "prize", "lottery", "claim", "refund", "update-account", "upi"
    ));

    private LinkSafetyChecker() {
    }

    @NonNull
    public static String normalizeUrl(@NonNull String rawUrl) {
        String trimmed = rawUrl.trim();
        if (trimmed.isEmpty()) {
            return trimmed;
        }
        String lower = trimmed.toLowerCase(Locale.US);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return "https://" + trimmed;
        }
        return trimmed;
    }

    public static void checkUrlAsync(
            @NonNull Context context,
            @NonNull String rawUrl,
            @NonNull Callback callback
    ) {
        final String normalizedUrl = normalizeUrl(rawUrl);
        CheckResult cached = CACHE.get(normalizedUrl);
        if (cached != null) {
            callback.onResult(cached);
            return;
        }

        final String clientId = context.getPackageName();
        EXECUTOR.execute(() -> {
            CheckResult result = evaluateUrl(normalizedUrl, clientId);
            CACHE.put(normalizedUrl, result);
            MAIN_HANDLER.post(() -> callback.onResult(result));
        });
    }

    @NonNull
    private static CheckResult evaluateUrl(@NonNull String normalizedUrl, @NonNull String clientId) {
        String apiKey = BuildConfig.WEB_RISK_API_KEY;
        if (!TextUtils.isEmpty(apiKey)) {
            String threatType = queryWebRisk(normalizedUrl, apiKey);
            if (threatType != null) {
                return new CheckResult(RiskLevel.HARMFUL, normalizedUrl, threatType);
            }
        }

        String heuristicReason = checkHeuristics(normalizedUrl);
        if (heuristicReason != null) {
            return new CheckResult(RiskLevel.HARMFUL, normalizedUrl, heuristicReason);
        }

        return new CheckResult(RiskLevel.SAFE, normalizedUrl, null);
    }

    @Nullable
    private static String queryWebRisk(@NonNull String urlToCheck, @NonNull String apiKey) {
        HttpURLConnection conn = null;
        try {
            String requestUrl = WEB_RISK_ENDPOINT
                    + "?key=" + Uri.encode(apiKey)
                    + "&threatTypes=MALWARE"
                    + "&threatTypes=SOCIAL_ENGINEERING"
                    + "&threatTypes=UNWANTED_SOFTWARE"
                    + "&threatTypes=SOCIAL_ENGINEERING_EXTENDED_COVERAGE"
                    + "&uri=" + Uri.encode(urlToCheck);
            URL endpoint = new URL(requestUrl);
            conn = (HttpURLConnection) endpoint.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);

            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }

            String responseText = readStream(conn.getInputStream());
            if (TextUtils.isEmpty(responseText)) {
                return null;
            }

            JSONObject json = new JSONObject(responseText);
            JSONObject threat = json.optJSONObject("threat");
            if (threat != null) {
                JSONArray threatTypes = threat.optJSONArray("threatTypes");
                if (threatTypes != null && threatTypes.length() > 0) {
                    return threatTypes.optString(0, "MALWARE");
                }
                return "MALWARE";
            }
        } catch (Exception ignored) {
            // Network/API unavailable: fall back to offline heuristics below.
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return null;
    }

    @Nullable
    private static String readStream(@Nullable InputStream inputStream) throws Exception {
        if (inputStream == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    @Nullable
    private static String checkHeuristics(@NonNull String normalizedUrl) {
        Uri uri = Uri.parse(normalizedUrl);
        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.US) : "";
        String host = uri.getHost() != null ? uri.getHost().toLowerCase(Locale.US) : "";
        String path = uri.getPath() != null ? uri.getPath().toLowerCase(Locale.US) : "";
        String rawLower = normalizedUrl.toLowerCase(Locale.US);

        if (TextUtils.isEmpty(host)) {
            return "invalid_host";
        }

        // Embedded userinfo / "@" redirect trick (e.g. https://trusted.com@evil.com)
        String authority = uri.getEncodedAuthority();
        if (authority != null && authority.contains("@")) {
            return "userinfo_redirect";
        }

        // Raw IPv4 or IPv6 host
        if (IPV4_PATTERN.matcher(host).matches() || (host.startsWith("[") && host.endsWith("]"))) {
            return "ip_host";
        }

        // Punycode / IDN homograph attack
        if (host.contains("xn--")) {
            return "punycode";
        }

        // Dangerous executable / APK download links
        for (String ext : DANGEROUS_EXTENSIONS) {
            if (path.endsWith(ext) || path.contains(ext + "?") || path.contains(ext + "/")) {
                return "dangerous_download";
            }
        }

        // Common URL shorteners hiding true destination
        String bareHost = host.startsWith("www.") ? host.substring(4) : host;
        if (URL_SHORTENERS.contains(bareHost)) {
            return "shortened_url";
        }

        // Suspicious / high-abuse TLDs
        for (String tld : SUSPICIOUS_TLDS) {
            if (host.endsWith(tld)) {
                return "suspicious_tld";
            }
        }

        // Excessive subdomains (e.g. secure.login.bank.account.verify.example.com)
        int dotCount = 0;
        for (int i = 0; i < host.length(); i++) {
            if (host.charAt(i) == '.') {
                dotCount++;
            }
        }
        if (dotCount >= 4) {
            return "excessive_subdomains";
        }

        // Insecure HTTP combined with sensitive phishing keywords
        if ("http".equals(scheme)) {
            for (String keyword : PHISHING_KEYWORDS) {
                if (rawLower.contains(keyword)) {
                    return "insecure_phishing_keyword";
                }
            }
        }

        return null;
    }

    public static void openUrlInBrowser(@NonNull Context context, @NonNull String rawUrl) {
        String normalized = normalizeUrl(rawUrl);
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(normalized));
        intent.addCategory(Intent.CATEGORY_BROWSABLE);
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, R.string.msg_no_browser_found, Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Linkifies web URLs inside a message bubble TextView without interfering with
     * long-press message actions or taps outside the link.
     */
    public static void applyClickableLinks(
            @NonNull TextView textView,
            @NonNull CharSequence rawText,
            @NonNull OnLinkClickListener listener
    ) {
        SpannableString spannable = new SpannableString(rawText);
        boolean hasLinks = Linkify.addLinks(spannable, Linkify.WEB_URLS);

        if (!hasLinks) {
            textView.setText(rawText);
            textView.setMovementMethod(null);
            return;
        }

        URLSpan[] urlSpans = spannable.getSpans(0, spannable.length(), URLSpan.class);
        for (URLSpan span : urlSpans) {
            int start = spannable.getSpanStart(span);
            int end = spannable.getSpanEnd(span);
            int flags = spannable.getSpanFlags(span);
            final String url = span.getURL();
            spannable.removeSpan(span);
            spannable.setSpan(new ClickableSpan() {
                @Override
                public void onClick(@NonNull View widget) {
                    listener.onLinkClick(url);
                }

                @Override
                public void updateDrawState(@NonNull TextPaint ds) {
                    super.updateDrawState(ds);
                    ds.setColor(textView.getCurrentTextColor());
                    ds.setUnderlineText(true);
                }
            }, start, end, flags);
        }

        textView.setText(spannable);
        textView.setMovementMethod(LinkTouchMovementMethod.getSharedInstance());
        textView.setHighlightColor(0x00000000);
    }

    /**
     * Custom LinkMovementMethod that only consumes touch events directly on a ClickableSpan,
     * allowing long-clicks and non-link clicks (such as failed-message retry) to propagate normally.
     */
    private static final class LinkTouchMovementMethod extends LinkMovementMethod {

        private static LinkTouchMovementMethod instance;

        static LinkTouchMovementMethod getSharedInstance() {
            if (instance == null) {
                instance = new LinkTouchMovementMethod();
            }
            return instance;
        }

        @Override
        public boolean onTouchEvent(TextView widget, Spannable buffer, MotionEvent event) {
            int action = event.getAction();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_DOWN) {
                int x = (int) event.getX();
                int y = (int) event.getY();

                x -= widget.getTotalPaddingLeft();
                y -= widget.getTotalPaddingTop();

                x += widget.getScrollX();
                y += widget.getScrollY();

                Layout layout = widget.getLayout();
                if (layout == null) {
                    return false;
                }
                int line = layout.getLineForVertical(y);
                int off = layout.getOffsetForHorizontal(line, x);

                ClickableSpan[] links = buffer.getSpans(off, off, ClickableSpan.class);
                if (links.length != 0) {
                    if (action == MotionEvent.ACTION_UP) {
                        links[0].onClick(widget);
                    } else {
                        Selection.setSelection(buffer, buffer.getSpanStart(links[0]), buffer.getSpanEnd(links[0]));
                    }
                    return true;
                }
                Selection.removeSelection(buffer);
                return false;
            }
            return false;
        }
    }
}
