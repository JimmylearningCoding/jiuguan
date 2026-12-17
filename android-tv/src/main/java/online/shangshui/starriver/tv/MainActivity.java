package online.shangshui.starriver.tv;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup.LayoutParams;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final int BACKGROUND = 0xff15110f;
    private static final int FOREGROUND = 0xfff6eada;
    private static final int MUTED = 0xffbeb0a1;
    private static final String SAVED_LINK = "display_link";
    private static final String WEBVIEW_CHECK = "(function(){try{return typeof fetch==='function'"
            + " && typeof AbortController==='function' && new Function('return ({n:1})?.n ?? 0')()===1}"
            + "catch(e){return false}})()";

    private SharedPreferences preferences;
    private String savedLink;
    private WebView browser;
    private boolean settingsOpen;
    private boolean immersive;
    private int settingsVersion;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        preferences = getSharedPreferences("table_display", MODE_PRIVATE);
        savedLink = TableLink.normalize(preferences.getString(SAVED_LINK, null));
        if (savedLink == null) showSettings();
        else openDisplay();
    }

    private void showSettings() {
        showSettings(false);
    }

    private void showSettings(boolean useLink) {
        disposeBrowser();
        settingsOpen = true;
        int version = ++settingsVersion;
        setDisplayFullscreen(false);
        LinearLayout panel = panel(R.string.settings_title);
        addDescription(panel, useLink ? R.string.settings_hint : R.string.pair_settings_hint);
        EditText input = new EditText(this);
        input.setId(View.generateViewId());
        input.setTextColor(FOREGROUND);
        input.setHintTextColor(MUTED);
        input.setTextSize(22);
        input.setSingleLine(true);
        input.setInputType(useLink
                ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                : InputType.TYPE_CLASS_NUMBER);
        if (!useLink) input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setHint(useLink ? R.string.url_hint : R.string.pair_hint);
        if (useLink && savedLink != null) input.setText(savedLink);
        if (Build.VERSION.SDK_INT >= 26) input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        panel.addView(input, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(58)));

        LinearLayout buttons = buttonBar(panel);
        Button open = addButton(buttons, useLink ? R.string.open_display : R.string.pair_now, () -> {});
        Runnable submit = () -> {
            if (!open.isEnabled()) return;
            String value = input.getText().toString().trim();
            if (useLink) {
                String valid = TableLink.normalize(value);
                if (valid == null) input.setError(getString(R.string.bad_link));
                else saveAndOpen(input, valid);
                return;
            }
            if (!value.matches("[0-9]{6}")) {
                input.setError(getString(R.string.pair_hint));
                return;
            }
            open.setEnabled(false);
            open.setText(R.string.pair_loading);
            new Thread(() -> {
                try {
                    String link = PairingClient.claim(value);
                    runOnUiThread(() -> {
                        if (version == settingsVersion && !isFinishing() && !isDestroyed()) saveAndOpen(input, link);
                    });
                } catch (Exception failure) {
                    int error = R.string.pair_network_error;
                    if (failure instanceof PairingClient.Rejected) {
                        int status = ((PairingClient.Rejected) failure).status;
                        if (status == 429) error = R.string.pair_throttled;
                        else if (status == 400 || status == 404 || status == 422) error = R.string.pair_invalid;
                    }
                    final int message = error;
                    runOnUiThread(() -> {
                        if (version != settingsVersion || isFinishing() || isDestroyed()) return;
                        open.setEnabled(true);
                        open.setText(R.string.pair_now);
                        input.setError(getString(message));
                        input.requestFocus();
                    });
                }
            }, "tv-pairing").start();
        };
        open.setOnClickListener(view -> submit.run());
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            submit.run();
            return true;
        });
        addButton(buttons, useLink ? R.string.use_pair_code : R.string.use_long_link, () -> showSettings(!useLink));
        if (savedLink != null) addButton(buttons, R.string.back_to_display, this::openDisplay);
        input.requestFocus();
        input.setNextFocusDownId(open.getId());
        open.setNextFocusUpId(input.getId());
    }

    private void saveAndOpen(EditText input, String link) {
        InputMethodManager ime = getSystemService(InputMethodManager.class);
        if (ime != null) ime.hideSoftInputFromWindow(input.getWindowToken(), 0);
        savedLink = link;
        preferences.edit().putString(SAVED_LINK, savedLink).apply();
        openDisplay();
    }

    private void openDisplay() {
        settingsVersion++;
        disposeBrowser();
        settingsOpen = false;
        setDisplayFullscreen(true);
        try {
            browser = new WebView(this);
            WebSettings web = browser.getSettings();
            web.setJavaScriptEnabled(true);
            web.setAllowFileAccess(false);
            web.setAllowContentAccess(false);
            web.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            web.setCacheMode(WebSettings.LOAD_DEFAULT);
            web.setTextZoom(100);
            CookieManager.getInstance().setAcceptCookie(false);
            browser.setBackgroundColor(BACKGROUND);
            browser.setContentDescription(getString(R.string.display_accessibility));
            FrameLayout screen = new FrameLayout(this);
            screen.setBackgroundColor(BACKGROUND);
            screen.addView(browser, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            TextView loading = text(R.string.loading_display, 23, MUTED);
            loading.setGravity(Gravity.CENTER);
            loading.setBackgroundColor(BACKGROUND);
            screen.addView(loading, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            browser.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    return TableLink.normalize(request.getUrl().toString()) == null;
                }

                @SuppressWarnings("deprecation")
                @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                    return TableLink.normalize(url) == null;
                }

                @Override public void onPageFinished(WebView view, String url) {
                    if (view != browser || (!TableLink.BASE.equals(url) && TableLink.normalize(url) == null)) return;
                    view.evaluateJavascript(WEBVIEW_CHECK, supported -> {
                        if (view != browser) return;
                        if ("true".equals(supported)) loading.setVisibility(View.GONE);
                        else showError(R.string.webview_unavailable);
                    });
                }

                @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                    if (view == browser && request.isForMainFrame()) deferError(view, R.string.connection_failed);
                }

                @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse error) {
                    if (view == browser && request.isForMainFrame()) deferError(view, R.string.connection_failed);
                }

                @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                    if (view == browser) showError(R.string.connection_failed);
                    return true;
                }
            });
            setContentView(screen);
            browser.requestFocus();
            browser.loadUrl(savedLink);
        } catch (RuntimeException unavailable) {
            showError(R.string.webview_unavailable);
        }
    }

    private void deferError(WebView source, int message) {
        source.post(() -> {
            if (browser == source) showError(message);
        });
    }

    private void showError(int message) {
        disposeBrowser();
        setDisplayFullscreen(false);
        LinearLayout panel = panel(R.string.app_name);
        addDescription(panel, message);
        LinearLayout buttons = buttonBar(panel);
        addButton(buttons, R.string.retry, this::openDisplay).requestFocus();
        addButton(buttons, R.string.edit_link, this::showSettings);
    }

    private LinearLayout panel(int title) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setPadding(dp(36), dp(24), dp(36), dp(24));
        scroll.addView(panel, new ScrollView.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        TextView heading = text(title, 32, FOREGROUND);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        panel.addView(heading, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        return panel;
    }

    private void addDescription(LinearLayout panel, int id) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(12), 0, dp(14));
        panel.addView(text(id, 19, MUTED), params);
    }

    private LinearLayout buttonBar(LinearLayout panel) {
        LinearLayout buttons = new LinearLayout(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(14);
        panel.addView(buttons, params);
        return buttons;
    }

    private Button addButton(LinearLayout buttons, int id, Runnable action) {
        Button button = new Button(this);
        button.setId(View.generateViewId());
        button.setText(id);
        button.setTextSize(18);
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(54));
        params.rightMargin = dp(14);
        buttons.addView(button, params);
        return button;
    }

    private TextView text(int id, int size, int color) {
        TextView view = new TextView(this);
        view.setText(id);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void disposeBrowser() {
        WebView previous = browser;
        browser = null;
        if (previous == null) return;
        if (previous.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) previous.getParent()).removeView(previous);
        }
        previous.destroy();
    }

    @SuppressWarnings("deprecation")
    private void setDisplayFullscreen(boolean enabled) {
        immersive = enabled;
        getWindow().getDecorView().setSystemUiVisibility(enabled
                ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY : 0);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && immersive) setDisplayFullscreen(true);
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (settingsOpen) super.onBackPressed();
        else showSettings();
    }

    @Override protected void onDestroy() {
        disposeBrowser();
        super.onDestroy();
    }
}
