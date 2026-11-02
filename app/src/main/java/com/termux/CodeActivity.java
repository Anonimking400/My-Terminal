package com.termux;

import android.app.Activity;
import android.app.AlertDialog;
<<<<<<< HEAD
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URLEncoder;

/** Menampilkan VS Code (code-server di Ubuntu) di dalam aplikasi lewat WebView. */
public class CodeActivity extends Activity {

    int port = 8080;
    boolean doLogin = true;
    String appName = "VS Code";
    String info = null;

    final Handler ui = new Handler(Looper.getMainLooper());
    WebView web;
    TextView status;
    volatile boolean alive = true;
    int zoomPct = 100;
    String pass = "";
    float density;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(MainActivity.C_SURFACE);
        getWindow().setNavigationBarColor(MainActivity.C_BG);
        density = getResources().getDisplayMetrics().density;
        String p = getIntent().getStringExtra("pass");
        if (p != null) pass = p;
        port = getIntent().getIntExtra("port", 8080);
        doLogin = getIntent().getBooleanExtra("login", true);
        String t = getIntent().getStringExtra("title");
        if (t != null) appName = t;
        info = getIntent().getStringExtra("info");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MainActivity.C_BG);

        FrameLayout stack = new FrameLayout(this);

        web = new WebView(this);
        web.setBackgroundColor(MainActivity.C_BG);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                status.setVisibility(View.GONE);
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
                if (req.isForMainFrame()) {
                    status.setText("Gagal memuat " + appName + ":\n" + err.getDescription()
                            + "\n\nCoba tombol muat ulang.");
                    status.setVisibility(View.VISIBLE);
                }
            }
        });
        stack.addView(web, new FrameLayout.LayoutParams(-1, -1));

        status = new TextView(this);
        status.setTextColor(MainActivity.C_TEXT);
        status.setBackgroundColor(MainActivity.C_BG);
        status.setGravity(Gravity.CENTER);
        status.setTextSize(14);
        status.setPadding(dp(32), dp(32), dp(32), dp(32));
        status.setText("Menunggu " + appName + " siap...");
        stack.addView(status, new FrameLayout.LayoutParams(-1, -1));

        root.addView(stack, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(buildBar(), new LinearLayout.LayoutParams(-1, dp(46)));
        setContentView(root);

        waitForServer();
    }

    int dp(float v) { return Math.round(v * density); }

    View buildBar() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setBackgroundColor(MainActivity.C_SURFACE);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        hs.addView(row, new FrameLayout.LayoutParams(-2, -1));

        chip(row, "\u27F3 Muat ulang", new View.OnClickListener() {
            public void onClick(View v) { loadLogin(); }
        });
        chip(row, "A\u2212", new View.OnClickListener() {
            public void onClick(View v) { zoom(-10); }
        });
        chip(row, "A+", new View.OnClickListener() {
            public void onClick(View v) { zoom(10); }
        });
        chip(row, "\uD83C\uDF10 Browser", new View.OnClickListener() {
            public void onClick(View v) { openExternal(); }
        });
        if (info != null) {
            chip(row, "\u2139 Akses", new View.OnClickListener() {
                public void onClick(View v) { showInfo(); }
            });
        }
        if (doLogin) {
            chip(row, "\uD83D\uDD11 Sandi", new View.OnClickListener() {
                public void onClick(View v) {
                    new AlertDialog.Builder(CodeActivity.this)
                            .setTitle("Sandi VS Code")
                            .setMessage(pass + "\n\nDipakai kalau login otomatis gagal.")
                            .setPositiveButton("OK", null)
                            .show();
                }
            });
        }
        chip(row, "\u2715 Tutup", new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        return hs;
    }

    void chip(LinearLayout row, String label, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(13);
        t.setTextColor(MainActivity.C_TEXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), 0, dp(14), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(MainActivity.C_CHIP);
        g.setCornerRadius(dp(16));
        t.setBackground(g);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(34));
        lp.setMargins(dp(4), 0, dp(4), 0);
        row.addView(t, lp);
    }

    // Buka di browser HP (Chrome, dll.). Server tetap berjalan di tab terminal.
    void openExternal() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("http://127.0.0.1:" + port + "/")));
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "Tidak ada browser yang bisa dibuka", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    void showInfo() {
        new AlertDialog.Builder(this)
                .setTitle("Cara mengakses " + appName)
                .setMessage(info)
                .setPositiveButton("Salin", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("", info));
                        android.widget.Toast.makeText(CodeActivity.this, "Disalin", android.widget.Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
=======
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URLEncoder;

/** Menampilkan VS Code (code-server di Ubuntu) di dalam aplikasi lewat WebView. */
public class CodeActivity extends Activity {

    int port = 8080;
    boolean doLogin = true;
    String appName = "VS Code";

    final Handler ui = new Handler(Looper.getMainLooper());
    WebView web;
    TextView status;
    volatile boolean alive = true;
    int zoomPct = 100;
    String pass = "";
    float density;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(MainActivity.C_SURFACE);
        getWindow().setNavigationBarColor(MainActivity.C_BG);
        density = getResources().getDisplayMetrics().density;
        String p = getIntent().getStringExtra("pass");
        if (p != null) pass = p;
        port = getIntent().getIntExtra("port", 8080);
        doLogin = getIntent().getBooleanExtra("login", true);
        String t = getIntent().getStringExtra("title");
        if (t != null) appName = t;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MainActivity.C_BG);

        FrameLayout stack = new FrameLayout(this);

        web = new WebView(this);
        web.setBackgroundColor(MainActivity.C_BG);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                status.setVisibility(View.GONE);
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
                if (req.isForMainFrame()) {
                    status.setText("Gagal memuat " + appName + ":\n" + err.getDescription()
                            + "\n\nCoba tombol muat ulang.");
                    status.setVisibility(View.VISIBLE);
                }
            }
        });
        stack.addView(web, new FrameLayout.LayoutParams(-1, -1));

        status = new TextView(this);
        status.setTextColor(MainActivity.C_TEXT);
        status.setBackgroundColor(MainActivity.C_BG);
        status.setGravity(Gravity.CENTER);
        status.setTextSize(14);
        status.setPadding(dp(32), dp(32), dp(32), dp(32));
        status.setText("Menunggu " + appName + " siap...");
        stack.addView(status, new FrameLayout.LayoutParams(-1, -1));

        root.addView(stack, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(buildBar(), new LinearLayout.LayoutParams(-1, dp(46)));
        setContentView(root);

        waitForServer();
    }

    int dp(float v) { return Math.round(v * density); }

    View buildBar() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setBackgroundColor(MainActivity.C_SURFACE);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        hs.addView(row, new FrameLayout.LayoutParams(-2, -1));

        chip(row, "\u27F3 Muat ulang", new View.OnClickListener() {
            public void onClick(View v) { loadLogin(); }
        });
        chip(row, "A\u2212", new View.OnClickListener() {
            public void onClick(View v) { zoom(-10); }
        });
        chip(row, "A+", new View.OnClickListener() {
            public void onClick(View v) { zoom(10); }
        });
        if (doLogin) {
            chip(row, "\uD83D\uDD11 Sandi", new View.OnClickListener() {
                public void onClick(View v) {
                    new AlertDialog.Builder(CodeActivity.this)
                            .setTitle("Sandi VS Code")
                            .setMessage(pass + "\n\nDipakai kalau login otomatis gagal.")
                            .setPositiveButton("OK", null)
                            .show();
                }
            });
        }
        chip(row, "\u2715 Tutup", new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        return hs;
    }

    void chip(LinearLayout row, String label, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(13);
        t.setTextColor(MainActivity.C_TEXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), 0, dp(14), 0);
        GradientDrawable g = new GradientDrawable();
        g.setColor(MainActivity.C_CHIP);
        g.setCornerRadius(dp(16));
        t.setBackground(g);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(34));
        lp.setMargins(dp(4), 0, dp(4), 0);
        row.addView(t, lp);
>>>>>>> branch 'main' of https://github.com/Anonimking400/My-Terminal.git
    }

    void zoom(int delta) {
        zoomPct = Math.max(50, Math.min(250, zoomPct + delta));
        web.getSettings().setTextZoom(zoomPct);
    }

    void setStatus(final String s) {
        ui.post(new Runnable() {
            public void run() {
                status.setText(s);
                status.setVisibility(View.VISIBLE);
            }
        });
    }

    void waitForServer() {
        new Thread(new Runnable() {
            public void run() {
                int attempt = 0;
                while (alive) {
                    attempt++;
                    setStatus("Menunggu " + appName + " siap... (" + attempt + ")\n\n"
                            + "Pertama kali bisa butuh 20-60 detik.");
                    try {
                        Socket s = new Socket();
                        s.connect(new InetSocketAddress("127.0.0.1", port), 800);
                        s.close();
                        ui.post(new Runnable() { public void run() { loadLogin(); } });
                        return;
                    } catch (Exception e) {
                        if (attempt >= 240) {
                            setStatus(appName + " tidak merespons.\n\n"
                                    + "Buka tab server di terminal untuk melihat pesan error.");
                            return;
                        }
                        try { Thread.sleep(1000); } catch (InterruptedException ignored) { }
                    }
                }
            }
        }).start();
    }

    void loadLogin() {
        if (!doLogin) {
            web.loadUrl("http://127.0.0.1:" + port + "/");
            return;
        }
        try {
            byte[] body = ("password=" + URLEncoder.encode(pass, "UTF-8")).getBytes("UTF-8");
            web.postUrl("http://127.0.0.1:" + port + "/login", body);
        } catch (Exception e) {
            web.loadUrl("http://127.0.0.1:" + port + "/");
        }
    }

    @Override
    public void onBackPressed() {
        finish();
    }

    @Override
    protected void onDestroy() {
        alive = false;
        try { web.destroy(); } catch (Throwable ignored) { }
        super.onDestroy();
    }
}
