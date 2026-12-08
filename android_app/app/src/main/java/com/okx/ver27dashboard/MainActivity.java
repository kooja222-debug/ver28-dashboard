package com.okx.ver27dashboard;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private WebView webView;
    private static final String DASHBOARD_URL = "https://kooja222-debug.github.io/ver28-dashboard/";

    public static class AndroidBridge {
        private final Context ctx;
        public AndroidBridge(Context ctx) { this.ctx = ctx.getApplicationContext(); }

        @JavascriptInterface
        public void notifyAlert(String title, String detail) {
            HealthCheckJobService.pushNotification(ctx, title, detail, 2703);
        }

        @JavascriptInterface
        public void testAlert() {
            HealthCheckJobService.pushNotification(
                ctx,
                "🔔 OKX 알림 테스트 성공",
                "푸시 알림과 진동이 정상 동작합니다. PC가 꺼지거나 봇이 멈추면 이 방식으로 즉시 알려드립니다.",
                2704
            );
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window win = getWindow();
        win.setStatusBarColor(Color.parseColor("#0b1120"));
        win.setNavigationBarColor(Color.parseColor("#0b1120"));

        HealthCheckJobService.ensureChannel(this);
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1001);
            }
        }
        MonitorForegroundService.start(this);
        HealthCheckJobService.schedule(this);
        HealthCheckJobService.scheduleAlarm(this);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#0b1120"));
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(true);

        webView.addJavascriptInterface(new AndroidBridge(this), "AndroidBridge");
        webView.setWebViewClient(new WebViewClient());
        setContentView(webView);
        webView.loadUrl(DASHBOARD_URL);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
