package com.termux;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.system.Os;
import android.system.StructStat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class MainActivity extends Activity {

    // Path ini HARUS sama dengan yang ter-hardcode di dalam bootstrap Termux.
    static final String FILES  = "/data/data/com.termux/files";
    static final String PREFIX = FILES + "/usr";
    static final String HOME   = FILES + "/home";

    static final int REQ_STORAGE = 1001;

    static final String ACT_UBUNTU = "com.termux.OPEN_UBUNTU";
    static final String ACT_NEW = "com.termux.NEW_SESSION";
    static final String ACT_RUN = "com.termux.RUN";
    static final String DEFAULT_KEYS =
            "ESC / - HOME UP END PGUP\nTAB CTRL ALT LEFT DOWN RIGHT PGDN";

    // Perintah: pasang proot-distro + Ubuntu kalau belum ada, lalu masuk ke Ubuntu.
    static final String UBUNTU_CMD =
            "command -v proot-distro >/dev/null 2>&1 || { apt update && apt install -y proot-distro; }; "
          + "[ -d \"$PREFIX/var/lib/proot-distro/installed-rootfs/ubuntu\" ] || proot-distro install ubuntu; "
          + "proot-distro login ubuntu; "
          + "exec \"$SHELL\" -l";

    // nama, foreground, background, cursor, lalu (opsional) 16 warna ANSI
    static final String[][] THEMES = {
            {"Hitam (bawaan)", "#ffffff", "#000000", "#ffffff"},
            {"Dracula", "#f8f8f2", "#282a36", "#f8f8f2",
                    "#21222c", "#ff5555", "#50fa7b", "#f1fa8c", "#bd93f9", "#ff79c6", "#8be9fd", "#f8f8f2",
                    "#6272a4", "#ff6e6e", "#69ff94", "#ffffa5", "#d6acff", "#ff92df", "#a4ffff", "#ffffff"},
            {"Solarized Dark", "#839496", "#002b36", "#93a1a1",
                    "#073642", "#dc322f", "#859900", "#b58900", "#268bd2", "#d33682", "#2aa198", "#eee8d5",
                    "#002b36", "#cb4b16", "#586e75", "#657b83", "#839496", "#6c71c4", "#93a1a1", "#fdf6e3"},
            {"Hijau Retro", "#33ff66", "#000000", "#33ff66"},
            {"Putih", "#24292f", "#ffffff", "#24292f",
                    "#24292f", "#cf222e", "#116329", "#4d2d00", "#0969da", "#8250df", "#1b7c83", "#6e7781",
                    "#57606a", "#a40e26", "#1a7f37", "#633c01", "#218bff", "#a475f9", "#3192aa", "#8c959f"},
            {"Nord", "#d8dee9", "#2e3440", "#d8dee9",
                    "#3b4252", "#bf616a", "#a3be8c", "#ebcb8b", "#81a1c1", "#b48ead", "#88c0d0", "#e5e9f0",
                    "#4c566a", "#bf616a", "#a3be8c", "#ebcb8b", "#81a1c1", "#b48ead", "#8fbcbb", "#eceff4"},
            {"Gruvbox Dark", "#ebdbb2", "#282828", "#ebdbb2",
                    "#282828", "#cc241d", "#98971a", "#d79921", "#458588", "#b16286", "#689d6a", "#a89984",
                    "#928374", "#fb4934", "#b8bb26", "#fabd2f", "#83a598", "#d3869b", "#8ec07c", "#ebdbb2"},
            {"Monokai", "#f8f8f2", "#272822", "#f8f8f2",
                    "#272822", "#f92672", "#a6e22e", "#f4bf75", "#66d9ef", "#ae81ff", "#a1efe4", "#f8f8f2",
                    "#75715e", "#f92672", "#a6e22e", "#f4bf75", "#66d9ef", "#ae81ff", "#a1efe4", "#f9f8f5"},
            {"Tokyo Night", "#c0caf5", "#1a1b26", "#c0caf5",
                    "#15161e", "#f7768e", "#9ece6a", "#e0af68", "#7aa2f7", "#bb9af7", "#7dcfff", "#a9b1d6",
                    "#414868", "#f7768e", "#9ece6a", "#e0af68", "#7aa2f7", "#bb9af7", "#7dcfff", "#c0caf5"}
    };

    // static supaya sesi tidak hilang kalau activity dibuat ulang
    static final List<TerminalSession> sessions = new ArrayList<TerminalSession>();
    static int current = 0;
    static final Map<TerminalSession, String> tabNames = new HashMap<TerminalSession, String>();

    final Handler ui = new Handler(Looper.getMainLooper());
    SharedPreferences prefs;
    LinearLayout root, tabsBox, keysBox, drawerBox;
    HorizontalScrollView tabsScroll;
    FrameLayout drawerLayer;
    ScrollView drawerPanel;
    View scrim;
    boolean drawerOpen;
    View topBar;
    int lastWidthDp = -1;
    int mode = -1;     // 0 = HP portrait (2 baris), 1 = layar lebar (1 baris), 2 = ringkas (keyboard terbuka di landscape)
    float fs = 1f;     // skala ukuran font sistem
    TerminalView terminal;
    TextView progress;
    ScrollView progressScroll;
    Button ctrlBtn, altBtn;
    volatile boolean ctrlOn = false, altOn = false;
    boolean vibrateOn;
    int themeIdx;
    float density;
    int fontSize;
    boolean volKeysOn;
    volatile boolean volCtrl, volFn;
    String keyLayout;
    String pendingAction;
    Intent pendingRun;

    // ============ Lifecycle ============

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("term", MODE_PRIVATE);
        density = getResources().getDisplayMetrics().density;
        fs = Math.min(1.3f, Math.max(1f, getResources().getConfiguration().fontScale));
        int defSp = getResources().getConfiguration().smallestScreenWidthDp >= 600 ? 15 : 14;
        fontSize = prefs.getInt("font", Math.round(defSp * density));
        themeIdx = prefs.getInt("theme", 0);
        if (themeIdx < 0 || themeIdx >= THEMES.length) themeIdx = 0;
        vibrateOn = prefs.getBoolean("vibrate", false);
        volKeysOn = prefs.getBoolean("volkeys", true);
        keyLayout = prefs.getString("keys", DEFAULT_KEYS);

        applyTheme(false);
        buildUi();

        startTermService();

        if (!sessions.isEmpty()) {
            attachCurrent();
            if (b == null) handleIntent(getIntent());
            return;
        }
        if (b == null) pendingAction = actionOf(getIntent());
        if (b == null && ACT_RUN.equals(getIntent().getAction())) pendingRun = getIntent();
        new Thread(new Runnable() {
            public void run() { setup(); }
        }).start();
    }

    // ============ UI ============

    void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor(THEMES[themeIdx][2]));

        topBar = buildTopBar();
        root.addView(topBar, new LinearLayout.LayoutParams(-1, Math.round(48 * density * uiScale())));

        FrameLayout stack = new FrameLayout(this);

        terminal = new TerminalView(this, null);
        terminal.setFocusable(true);
        terminal.setFocusableInTouchMode(true);
        terminal.setTerminalViewClient((TerminalViewClient) makeClient(TerminalViewClient.class));
        terminal.setTextSize(fontSize);
        applyFont();
        stack.addView(terminal, new FrameLayout.LayoutParams(-1, -1));

        progressScroll = new ScrollView(this);
        progressScroll.setBackgroundColor(Color.BLACK);
        progress = new TextView(this);
        progress.setTextColor(Color.WHITE);
        progress.setTypeface(android.graphics.Typeface.MONOSPACE);
        progress.setTextSize(12);
        progress.setPadding(24, 24, 24, 24);
        progressScroll.addView(progress);
        stack.addView(progressScroll, new FrameLayout.LayoutParams(-1, -1));

        root.addView(stack, new LinearLayout.LayoutParams(-1, 0, 1f));
        keysBox = new LinearLayout(this);
        keysBox.setOrientation(LinearLayout.VERTICAL);
        keysBox.setBackgroundColor(C_BG);
        root.addView(keysBox, new LinearLayout.LayoutParams(-1, -2));
        mode = 0;
        rebuildKeys();

        FrameLayout window = new FrameLayout(this);
        window.addView(root, new FrameLayout.LayoutParams(-1, -1));
        buildDrawerShell();
        window.addView(drawerLayer, new FrameLayout.LayoutParams(-1, -1));
        setContentView(window);
        getWindow().setStatusBarColor(C_SURFACE);
        getWindow().setNavigationBarColor(C_BG);

        // Sesuaikan tampilan setiap kali ukuran layar berubah (rotasi, keyboard, split-screen)
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View v, int l, int t, int r, int b,
                                       int ol, int ot, int or, int ob) {
                if ((r - l) != (or - ol) || (b - t) != (ob - ot)) {
                    root.post(new Runnable() { public void run() { adaptLayout(); } });
                }
            }
        });
        root.post(new Runnable() { public void run() { adaptLayout(); } });
    }

    // ============ Tema tampilan aplikasi ============

    static final int C_BG      = 0xFF0D1117;
    static final int C_SURFACE = 0xFF161B22;
    static final int C_CHIP    = 0xFF21262D;
    static final int C_ACCENT  = 0xFF00E676;
    static final int C_TEXT    = 0xFFE6EDF3;
    static final int C_DIM     = 0xFF8B949E;
    static final int C_RED     = 0xFFFF6B6B;

    int dp(float v) { return Math.round(v * density); }

    Drawable rounded(int fill, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        return g;
    }

    Drawable ripple(int fill, float radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF),
                rounded(fill, radius), rounded(Color.WHITE, radius));
    }

    TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    ImageButton iconButton(int res) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(res);
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setPadding(dp(12), dp(12), dp(12), dp(12));
        b.setBackground(ripple(0x00000000, dp(24)));
        return b;
    }

    View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(C_SURFACE);

        ImageButton burger = iconButton(R.drawable.ic_menu);
        burger.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openDrawer(); }
        });
        bar.addView(burger, new LinearLayout.LayoutParams(dp(48), -1));

        tabsScroll = new HorizontalScrollView(this);
        tabsScroll.setHorizontalScrollBarEnabled(false);
        tabsBox = new LinearLayout(this);
        tabsBox.setOrientation(LinearLayout.HORIZONTAL);
        tabsScroll.addView(tabsBox, new FrameLayout.LayoutParams(-2, -1));
        bar.addView(tabsScroll, new LinearLayout.LayoutParams(0, -1, 1f));

        ImageButton plus = iconButton(R.drawable.ic_add);
        plus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { addSession(null); }
        });
        bar.addView(plus, new LinearLayout.LayoutParams(dp(48), -1));
        return bar;
    }

    Button flatButton(String label, int bg) {
        Button bt = new Button(this);
        bt.setText(label);
        bt.setAllCaps(false);
        bt.setTextColor(Color.WHITE);
        bt.setTextSize(15);
        bt.setPadding(0, 0, 0, 0);
        bt.setMinWidth(0);
        bt.setMinHeight(0);
        bt.setMinimumWidth(0);
        bt.setMinimumHeight(0);
        bt.setBackgroundColor(bg);
        bt.setGravity(Gravity.CENTER);
        return bt;
    }

    String tabLabel(int idx) {
        String base = tabNames.get(sessions.get(idx));
        if (base == null) base = "Termux";
        int total = 0, nth = 0;
        for (int i = 0; i < sessions.size(); i++) {
            String b = tabNames.get(sessions.get(i));
            if (b == null) b = "Termux";
            if (b.equals(base)) {
                total++;
                if (i <= idx) nth++;
            }
        }
        return total > 1 ? base + " " + nth : base;
    }

    void refreshTabs() {
        tabsBox.removeAllViews();
        for (int i = 0; i < sessions.size(); i++) {
            final int idx = i;
            boolean active = (i == current);
            TextView t = tv(tabLabel(i), 13, active ? C_BG : C_TEXT, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(14), 0, dp(14), 0);
            t.setBackground(ripple(active ? C_ACCENT : C_CHIP, dp(16)));
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    current = idx;
                    attachCurrent();
                }
            });
            t.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    confirmClose(idx);
                    return true;
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(32));
            lp.setMargins(dp(3), 0, dp(3), 0);
            lp.gravity = Gravity.CENTER_VERTICAL;
            tabsBox.addView(t, lp);
        }
        tabsScroll.post(new Runnable() {
            public void run() {
                View c = tabsBox.getChildAt(current);
                if (c != null) tabsScroll.smoothScrollTo(Math.max(0, c.getLeft() - dp(48)), 0);
            }
        });
    }

    void confirmClose(final int idx) {
        if (idx < 0 || idx >= sessions.size()) return;
        new AlertDialog.Builder(this)
                .setTitle("Tutup tab \"" + tabLabel(idx) + "\"?")
                .setMessage("Proses yang sedang berjalan di tab ini akan dihentikan.")
                .setPositiveButton("Tutup", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (idx < sessions.size()) sessions.get(idx).finishIfRunning();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ----- Tombol ekstra (bisa diatur lewat menu) -----

    static class KeySpec {
        String label;
        String seq;     // yang dikirim ke terminal; null untuk tombol toggle
        int toggle;     // 0 = bukan toggle, 1 = CTRL, 2 = ALT
    }

    static String seqFor(String name) {
        if (name.equals("ESC")) return "\u001b";
        if (name.equals("TAB")) return "\t";
        if (name.equals("ENTER")) return "\r";
        if (name.equals("BKSP")) return "\u007f";
        if (name.equals("DELETE")) return "\u001b[3~";
        if (name.equals("INS")) return "\u001b[2~";
        if (name.equals("HOME")) return "\u001b[H";
        if (name.equals("END")) return "\u001b[F";
        if (name.equals("PGUP")) return "\u001b[5~";
        if (name.equals("PGDN")) return "\u001b[6~";
        if (name.equals("UP")) return "\u001b[A";
        if (name.equals("DOWN")) return "\u001b[B";
        if (name.equals("RIGHT")) return "\u001b[C";
        if (name.equals("LEFT")) return "\u001b[D";
        if (name.equals("SPACE")) return " ";
        if (name.equals("COMMA")) return ",";
        if (name.equals("F1")) return "\u001bOP";
        if (name.equals("F2")) return "\u001bOQ";
        if (name.equals("F3")) return "\u001bOR";
        if (name.equals("F4")) return "\u001bOS";
        if (name.equals("F5")) return "\u001b[15~";
        if (name.equals("F6")) return "\u001b[17~";
        if (name.equals("F7")) return "\u001b[18~";
        if (name.equals("F8")) return "\u001b[19~";
        if (name.equals("F9")) return "\u001b[20~";
        if (name.equals("F10")) return "\u001b[21~";
        if (name.equals("F11")) return "\u001b[23~";
        if (name.equals("F12")) return "\u001b[24~";
        if (name.length() == 3 && name.startsWith("C-")) {
            char c = Character.toLowerCase(name.charAt(2));
            if (c >= 'a' && c <= 'z') return String.valueOf((char) (c - 'a' + 1));
        }
        return null;
    }

    static String labelFor(String name) {
        if (name.equals("UP")) return "\u2191";
        if (name.equals("DOWN")) return "\u2193";
        if (name.equals("LEFT")) return "\u2190";
        if (name.equals("RIGHT")) return "\u2192";
        if (name.equals("BKSP")) return "\u232B";
        if (name.equals("ENTER")) return "\u21B5";
        if (name.equals("COMMA")) return ",";
        if (name.equals("SPACE")) return "SPC";
        if (name.length() == 3 && name.startsWith("C-")) return "^" + name.substring(2);
        return name;
    }

    static List<List<KeySpec>> parseKeys(String layout) {
        List<List<KeySpec>> rows = new ArrayList<List<KeySpec>>();
        for (String line : layout.split("\n")) {
            List<KeySpec> row = new ArrayList<KeySpec>();
            for (String tok : line.trim().split("\\s+")) {
                if (tok.length() == 0) continue;
                KeySpec k = new KeySpec();
                String up = tok.toUpperCase();
                if (up.equals("CTRL")) {
                    k.label = "CTRL";
                    k.toggle = 1;
                } else if (up.equals("ALT")) {
                    k.label = "ALT";
                    k.toggle = 2;
                } else {
                    String sq = seqFor(up);
                    if (sq != null) {
                        k.seq = sq;
                        k.label = labelFor(up);
                    } else {
                        k.seq = tok;
                        k.label = tok;
                    }
                }
                row.add(k);
            }
            if (!row.isEmpty()) rows.add(row);
        }
        if (rows.isEmpty() && !layout.equals(DEFAULT_KEYS)) return parseKeys(DEFAULT_KEYS);
        return rows;
    }

    // Dipanggil saat ukuran layar berubah: pilih mode tampilan yang cocok.
    void adaptLayout() {
        if (root == null) return;
        density = getResources().getDisplayMetrics().density;
        int w = Math.round(root.getWidth() / density);
        int h = Math.round(root.getHeight() / density);
        if (w == 0 || h == 0) return;
        int m = (h < 300) ? 2 : (w >= 600 ? 1 : 0);
        if (m == mode && w == lastWidthDp) return;
        mode = m;
        lastWidthDp = w;
        ViewGroup.LayoutParams tl = topBar.getLayoutParams();
        tl.height = Math.round((m == 2 ? 36 : 48) * density * uiScale());
        topBar.setLayoutParams(tl);
        rebuildKeys();
    }

    void rebuildKeys() {
        keysBox.removeAllViews();
        ctrlBtn = null;
        altBtn = null;
        int h = Math.round((mode == 2 ? 36 : 44) * density * uiScale());
        int widthPx = (root != null && root.getWidth() > 0) ? root.getWidth()
                : getResources().getDisplayMetrics().widthPixels;
        int widthDp = Math.round(widthPx / density);
        final int minKey = 42;
        List<List<KeySpec>> rows = parseKeys(keyLayout);

        if (mode == 0) {
            // HP potret: bungkus ke baris baru kalau layar terlalu sempit
            int maxPerRow = Math.max(4, widthDp / minKey);
            for (List<KeySpec> r : rows) {
                int n = r.size();
                int chunks = (n + maxPerRow - 1) / maxPerRow;
                int per = (n + chunks - 1) / chunks;
                for (int i = 0; i < n; i += per) {
                    LinearLayout row = newRow(h);
                    for (int j = i; j < Math.min(n, i + per); j++) addKey(row, r.get(j));
                    keysBox.addView(row);
                }
            }
        } else {
            // Layar lebar / ringkas: satu baris; bisa digeser kalau tidak muat
            List<KeySpec> all = new ArrayList<KeySpec>();
            for (List<KeySpec> r : rows) all.addAll(r);
            int need = all.size() * minKey;
            LinearLayout row = newRow(h);
            for (KeySpec k : all) addKey(row, k);
            if (need <= widthDp) {
                keysBox.addView(row);
            } else {
                HorizontalScrollView hs = new HorizontalScrollView(this);
                hs.setHorizontalScrollBarEnabled(false);
                hs.addView(row, new FrameLayout.LayoutParams(dp(need), h));
                keysBox.addView(hs, new LinearLayout.LayoutParams(-1, h));
            }
        }
        refreshToggles();
    }

    void addKey(LinearLayout row, KeySpec k) {
        if (k.toggle == 1) ctrlBtn = toggleKey(row, k.label, true);
        else if (k.toggle == 2) altBtn = toggleKey(row, k.label, false);
        else key(row, k.label, k.seq);
    }

    // Aplikasi layar penuh (dialog, nano, vim, htop) mengaktifkan "mode kursor aplikasi":
    // panah harus dikirim sebagai ESC O A/B/C/D, bukan ESC [ A/B/C/D.
    boolean cursorAppMode() {
        try {
            TerminalSession ts = curr();
            if (ts == null) return false;
            Object emu = ts.getEmulator();
            if (emu == null) return false;
            Object r = emu.getClass().getMethod("isCursorKeysApplicationMode").invoke(emu);
            return r instanceof Boolean && (Boolean) r;
        } catch (Throwable t) {
            return false;
        }
    }

    String adaptCursorSeq(String seq) {
        if (seq.length() == 3 && seq.charAt(0) == '\u001b' && seq.charAt(1) == '[') {
            char c = seq.charAt(2);
            if (c == 'A' || c == 'B' || c == 'C' || c == 'D' || c == 'H' || c == 'F') {
                if (cursorAppMode()) return "\u001bO" + c;
            }
        }
        return seq;
    }

    // Kirim urutan tombol dengan memperhitungkan CTRL/ALT yang sedang aktif.
    void sendKeyWithMods(String seq) {
        seq = adaptCursorSeq(seq);
        boolean c = ctrlOn, a = altOn;
        if (c && seq.length() == 1) {
            char ch = Character.toLowerCase(seq.charAt(0));
            if (ch >= 'a' && ch <= 'z') seq = String.valueOf((char) (ch - 'a' + 1));
        }
        if (a) seq = "\u001b" + seq;
        if (c || a) {
            ctrlOn = false;
            altOn = false;
            refreshToggles();
        }
        sendRaw(seq);
    }

    LinearLayout newRow(int heightPx) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(-1, heightPx));
        return row;
    }

    Button baseButton(LinearLayout row, String label) {
        Button bt = new Button(this);
        bt.setText(label);
        bt.setAllCaps(false);
        bt.setTextColor(C_TEXT);
        bt.setTextSize(13);
        bt.setPadding(0, 0, 0, 0);
        bt.setMinWidth(0);
        bt.setMinHeight(0);
        bt.setMinimumWidth(0);
        bt.setMinimumHeight(0);
        bt.setGravity(Gravity.CENTER);
        bt.setBackground(ripple(C_CHIP, dp(8)));
        bt.setStateListAnimator(null);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        row.addView(bt, lp);
        return bt;
    }

    void key(LinearLayout row, String label, final String seq) {
        baseButton(row, label).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                buzz();
                sendKeyWithMods(seq);
            }
        });
    }

    Button toggleKey(LinearLayout row, String label, final boolean isCtrl) {
        final Button bt = baseButton(row, label);
        bt.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                buzz();
                if (isCtrl) ctrlOn = !ctrlOn; else altOn = !altOn;
                refreshToggles();
            }
        });
        return bt;
    }

    void refreshToggles() {
        ui.post(new Runnable() {
            public void run() {
                if (ctrlBtn != null) {
                    ctrlBtn.setBackground(ripple(ctrlOn ? C_ACCENT : C_CHIP, dp(8)));
                    ctrlBtn.setTextColor(ctrlOn ? C_BG : C_TEXT);
                }
                if (altBtn != null) {
                    altBtn.setBackground(ripple(altOn ? C_ACCENT : C_CHIP, dp(8)));
                    altBtn.setTextColor(altOn ? C_BG : C_TEXT);
                }
            }
        });
    }

    void buzz() {
        if (!vibrateOn) return;
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(15);
        } catch (Throwable ignored) { }
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    TerminalSession curr() {
        if (sessions.isEmpty()) return null;
        if (current >= sessions.size()) current = sessions.size() - 1;
        return sessions.get(current);
    }

    void sendRaw(String s) {
        TerminalSession ts = curr();
        if (ts == null) return;
        try {
            byte[] b = s.getBytes("UTF-8");
            ts.write(b, 0, b.length);
        } catch (Exception ignored) { }
    }

    void log(final String s) {
        ui.post(new Runnable() {
            public void run() {
                progress.append(s);
                if (importDlg != null && s.trim().length() > 0) importDlg.setMessage(s.trim());
                progressScroll.post(new Runnable() {
                    public void run() { progressScroll.fullScroll(View.FOCUS_DOWN); }
                });
            }
        });
    }

    // ============ Menu ============

    // ============ Menu burger (drawer) ============

    interface BoolAction { boolean run(); }

    void buildDrawerShell() {
        drawerLayer = new FrameLayout(this);
        drawerLayer.setVisibility(View.GONE);

        scrim = new View(this);
        scrim.setBackgroundColor(0xAA000000);
        scrim.setAlpha(0f);
        scrim.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { closeDrawer(); }
        });
        drawerLayer.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        int w = Math.min(dp(320), Math.round(getResources().getDisplayMetrics().widthPixels * 0.86f));
        drawerPanel = new ScrollView(this);
        drawerPanel.setBackgroundColor(C_SURFACE);
        drawerPanel.setFillViewport(true);
        drawerPanel.setElevation(dp(8));
        drawerBox = new LinearLayout(this);
        drawerBox.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.addView(drawerBox, new FrameLayout.LayoutParams(-1, -2));
        drawerLayer.addView(drawerPanel, new FrameLayout.LayoutParams(w, -1));
        drawerPanel.setTranslationX(-w);
    }

    void openDrawer() {
        if (drawerOpen) return;
        drawerOpen = true;
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(terminal.getWindowToken(), 0);
        } catch (Throwable ignored) { }
        rebuildDrawer();
        int w = Math.min(dp(320), Math.round(getResources().getDisplayMetrics().widthPixels * 0.86f));
        drawerPanel.getLayoutParams().width = w;
        drawerPanel.requestLayout();
        drawerLayer.setVisibility(View.VISIBLE);
        drawerPanel.setTranslationX(-w);
        scrim.setAlpha(0f);
        drawerPanel.animate().translationX(0).setDuration(200).start();
        scrim.animate().alpha(1f).setDuration(200).start();
    }

    void closeDrawer() {
        if (!drawerOpen) return;
        drawerOpen = false;
        int w = drawerPanel.getLayoutParams().width;
        scrim.animate().alpha(0f).setDuration(180).start();
        drawerPanel.animate().translationX(-w).setDuration(180)
                .withEndAction(new Runnable() {
                    public void run() {
                        if (!drawerOpen) drawerLayer.setVisibility(View.GONE);
                    }
                }).start();
    }

    @Override
    public void onBackPressed() {
        if (drawerOpen) closeDrawer();
        else super.onBackPressed();
    }

    void drawerSection(String title) {
        TextView t = tv(title, 11, C_ACCENT, true);
        t.setLetterSpacing(0.12f);
        t.setPadding(dp(20), dp(18), dp(20), dp(4));
        drawerBox.addView(t);
    }

    void drawerDivider() {
        View v = new View(this);
        v.setBackgroundColor(0x22FFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 1);
        lp.setMargins(dp(20), dp(10), dp(20), dp(6));
        drawerBox.addView(v, lp);
    }

    LinearLayout drawerRow(String emoji, String label, String sub, int labelColor) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(20), dp(6), dp(16), dp(6));
        r.setMinimumHeight(dp(52));
        r.setBackground(ripple(0x00000000, 0));

        TextView e = tv(emoji, 19, C_TEXT, false);
        e.setGravity(Gravity.CENTER);
        r.addView(e, new LinearLayout.LayoutParams(dp(36), -2));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(tv(label, 15, labelColor, false));
        if (sub != null) col.addView(tv(sub, 12, C_DIM, false));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
        cl.leftMargin = dp(8);
        r.addView(col, cl);

        drawerBox.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return r;
    }

    void drawerItem(String emoji, String label, String sub, final Runnable action) {
        drawerRow(emoji, label, sub, C_TEXT).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                closeDrawer();
                action.run();
            }
        });
    }

    void drawerToggle(String emoji, String label, String sub, boolean on, final BoolAction action) {
        LinearLayout r = drawerRow(emoji, label, sub, C_TEXT);
        final Switch sw = new Switch(this);
        sw.setChecked(on);
        sw.setClickable(false);
        r.addView(sw);
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { sw.setChecked(action.run()); }
        });
    }

    TextView miniChip(String s, View.OnClickListener l) {
        TextView t = tv(s, 14, C_TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), 0, dp(14), 0);
        t.setBackground(ripple(C_CHIP, dp(10)));
        t.setOnClickListener(l);
        return t;
    }

    void drawerFontRow() {
        LinearLayout r = drawerRow("Aa", "Ukuran huruf", null, C_TEXT);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36));
        lp.leftMargin = dp(8);
        r.addView(miniChip("A\u2212", new View.OnClickListener() {
            public void onClick(View v) { changeFont(false); }
        }), lp);
        r.addView(miniChip("A+", new View.OnClickListener() {
            public void onClick(View v) { changeFont(true); }
        }), lp);
    }

    void rebuildDrawer() {
        drawerBox.removeAllViews();

        // Kepala
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(20), dp(24), dp(20), dp(20));
        head.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF14452E, 0xFF161B22}));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher);
        head.addView(logo, new LinearLayout.LayoutParams(dp(56), dp(56)));
        TextView title = tv(getString(R.string.app_name), 20, C_TEXT, true);
        title.setPadding(0, dp(12), 0, 0);
        head.addView(title);
        TextView sub = tv(sessions.size() + " tab aktif  \u2022  Termux + Ubuntu", 12, C_DIM, false);
        head.addView(sub);
        drawerBox.addView(head, new LinearLayout.LayoutParams(-1, -2));

        drawerSection("SESI");
        drawerItem("\u2795", "Terminal baru", null, new Runnable() {
            public void run() { addSession(null); }
        });
        drawerItem("\uD83D\uDC27", "Ubuntu", "Pasang otomatis & buka", new Runnable() {
            public void run() { addSession(new String[]{"-c", UBUNTU_CMD}, "Ubuntu"); }
        });
        drawerItem("\u274C", "Tutup tab ini", null, new Runnable() {
            public void run() { closeCurrent(); }
        });

        drawerSection("ALAT");
        drawerItem("\uD83D\uDEE0", "Alat pengembang", "Python, Node.js, Git, compiler", new Runnable() {
            public void run() { devTools(); }
        });
        drawerItem("\uD83D\uDCBB", "VS Code", "Editor kode di dalam aplikasi", new Runnable() {
            public void run() { openCode(); }
        });
        drawerItem("\uD83E\uDD16", "AI lokal (llama.cpp)", "Pasang model & chat offline", new Runnable() {
            public void run() { startActivity(new Intent(MainActivity.this, AiActivity.class)); }
        });
        drawerItem("\uD83D\uDD11", "SSH server", "Masuk dari laptop lewat WiFi", new Runnable() {
            public void run() { sshMenu(); }
        });
        drawerItem("\uD83D\uDCC1", "Akses penyimpanan", "Folder ~/storage", new Runnable() {
            public void run() { requestStorage(); }
        });

        drawerSection("TAMPILAN");
        drawerItem("\uD83C\uDFA8", "Tema warna", THEMES[themeIdx][0], new Runnable() {
            public void run() { pickTheme(); }
        });
        drawerItem("\uD83D\uDD24", "Font terminal", fontName(), new Runnable() {
            public void run() { pickFont(); }
        });
        drawerFontRow();
        drawerItem("\u2328", "Atur tombol ekstra", null, new Runnable() {
            public void run() { editKeys(); }
        });
        drawerItem("\uD83D\uDCCB", "Tempel dari clipboard", null, new Runnable() {
            public void run() { pasteClipboard(); }
        });

        drawerSection("PENGATURAN");
        drawerToggle("\uD83D\uDD0A", "Tombol volume", "Vol Bawah = Ctrl, Vol Atas = Fn",
                volKeysOn, new BoolAction() {
                    public boolean run() { return toggleVolKeys(); }
                });
        drawerToggle("\uD83D\uDCF3", "Getar tombol", "Saat menekan tombol ekstra",
                vibrateOn, new BoolAction() {
                    public boolean run() { return toggleVibrate(); }
                });
        drawerToggle("\uD83D\uDD0B", "Cegah tidur", "Wake lock saat sesi berjalan",
                prefs.getBoolean("wakelock", true), new BoolAction() {
                    public boolean run() { return toggleWakeLock(); }
                });
        drawerItem("\u26A1", "Abaikan optimasi baterai", null, new Runnable() {
            public void run() { batteryOpt(); }
        });

        drawerSection("DATA");
        drawerItem("\uD83D\uDCBE", "Cadangkan sekarang", "Home Termux + data Ubuntu ke Download", new Runnable() {
            public void run() { backupNow(); }
        });
        drawerItem("\u267B", "Pulihkan cadangan", "Dari file .tar.gz", new Runnable() {
            public void run() { restoreBackup(); }
        });
        drawerToggle("\uD83D\uDDD3", "Cadangan otomatis", "Seminggu sekali saat aplikasi dibuka",
                prefs.getBoolean("autobackup", false), new BoolAction() {
                    public boolean run() { return toggleAutoBackup(); }
                });
        drawerItem("\uD83D\uDCE6", "Ekspor paket", "Termux + Ubuntu jadi satu file", new Runnable() {
            public void run() { exportPayload(); }
        });
        drawerItem("\uD83D\uDCE5", "Impor paket", "Dari file payload", new Runnable() {
            public void run() { importPayload(); }
        });

        drawerDivider();
        drawerRow("\uD83D\uDEAA", "Keluar", "Hentikan semua sesi", C_RED)
                .setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        closeDrawer();
                        exitAll();
                    }
                });

        View pad = new View(this);
        drawerBox.addView(pad, new LinearLayout.LayoutParams(-1, dp(24)));
    }

    boolean toggleVolKeys() {
        volKeysOn = !volKeysOn;
        prefs.edit().putBoolean("volkeys", volKeysOn).apply();
        return volKeysOn;
    }

    boolean toggleVibrate() {
        vibrateOn = !vibrateOn;
        prefs.edit().putBoolean("vibrate", vibrateOn).apply();
        if (vibrateOn) buzz();
        return vibrateOn;
    }

    void pickTheme() {
        String[] names = new String[THEMES.length];
        for (int i = 0; i < THEMES.length; i++) names[i] = THEMES[i][0];
        new AlertDialog.Builder(this)
                .setTitle("Pilih tema")
                .setItems(names, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        themeIdx = which;
                        prefs.edit().putInt("theme", which).apply();
                        applyTheme(true);
                        root.setBackgroundColor(Color.parseColor(THEMES[which][2]));
                    }
                })
                .show();
    }

    // Tema diterapkan lewat reflection supaya tahan beda versi library.
    void applyTheme(boolean refresh) {
        try {
            String[] th = THEMES[themeIdx];
            Properties p = new Properties();
            p.setProperty("foreground", th[1]);
            p.setProperty("background", th[2]);
            p.setProperty("cursor", th[3]);
            for (int ci = 4; ci < th.length && ci < 20; ci++) p.setProperty("color" + (ci - 4), th[ci]);
            Class<?> c = Class.forName("com.termux.terminal.TerminalColors");
            Object scheme = c.getField("COLOR_SCHEME").get(null);
            scheme.getClass().getMethod("updateWith", Properties.class).invoke(scheme, p);
            if (refresh) {
                for (TerminalSession s : sessions) {
                    Object emu = s.getEmulator();
                    if (emu == null) continue;
                    Object colors = emu.getClass().getField("mColors").get(emu);
                    colors.getClass().getMethod("reset").invoke(colors);
                }
            }
        } catch (Throwable ignored) { }
        if (terminal != null) terminal.onScreenUpdated();
    }

    void changeFont(boolean bigger) {
        int step = Math.max(2, Math.round(2 * density));
        fontSize += bigger ? step : -step;
        fontSize = Math.max(Math.round(8 * density), Math.min(Math.round(40 * density), fontSize));
        terminal.setTextSize(fontSize);
        prefs.edit().putInt("font", fontSize).apply();
    }

    void pasteClipboard() {
        TerminalSession ts = curr();
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData cd = cm.getPrimaryClip();
        if (ts != null && ts.getEmulator() != null && cd != null && cd.getItemCount() > 0) {
            CharSequence t = cd.getItemAt(0).coerceToText(this);
            if (t != null && t.length() > 0) ts.getEmulator().paste(t.toString());
        }
    }

    // ============ Client Termux (dibuat dinamis supaya tahan beda versi library) ============

    Object makeClient(Class<?> iface) {
        InvocationHandler h = new InvocationHandler() {
            public Object invoke(Object proxy, Method m, Object[] a) {
                String n = m.getName();
                if (n.equals("hashCode")) return System.identityHashCode(proxy);
                if (n.equals("equals")) return proxy == a[0];
                if (n.equals("toString")) return "TermuxClient";

                if (n.equals("onTextChanged")) {
                    final Object changed = a[0];
                    ui.post(new Runnable() { public void run() {
                        if (terminal != null && curr() == changed) terminal.onScreenUpdated();
                    }});
                    return null;
                }
                if (n.equals("onSessionFinished")) {
                    final Object fin = a[0];
                    ui.post(new Runnable() { public void run() { sessionEnded(fin); }});
                    return null;
                }
                if (n.equals("onCopyTextToClipboard")) {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("", String.valueOf(a[1])));
                    return null;
                }
                if (n.equals("onPasteTextFromClipboard")) {
                    ui.post(new Runnable() { public void run() { pasteClipboard(); }});
                    return null;
                }
                if (n.equals("onSingleTapUp")) {
                    ui.post(new Runnable() { public void run() {
                        terminal.requestFocus();
                        InputMethodManager imm = (InputMethodManager)
                                getSystemService(Context.INPUT_METHOD_SERVICE);
                        imm.showSoftInput(terminal, InputMethodManager.SHOW_IMPLICIT);
                    }});
                    return null;
                }
                if (n.equals("onScale")) {
                    float scale = (Float) a[0];
                    if (scale < 0.9f || scale > 1.1f) {
                        changeFont(scale > 1f);
                        return 1.0f;
                    }
                    return scale;
                }
                if (n.equals("shouldEnforceCharBasedInput")) return true;
                if (n.equals("isTerminalViewSelected")) return true;
                if (n.equals("getTerminalCursorStyle")) return Integer.valueOf(0);
                if (n.equals("onKeyDown") && volKeysOn) {
                    int code = (Integer) a[0];
                    if (code == KeyEvent.KEYCODE_VOLUME_DOWN) { volCtrl = true; return true; }
                    if (code == KeyEvent.KEYCODE_VOLUME_UP) { volFn = true; return true; }
                    return false;
                }
                if (n.equals("onKeyUp") && volKeysOn) {
                    int code = (Integer) a[0];
                    if (code == KeyEvent.KEYCODE_VOLUME_DOWN) { volCtrl = false; return true; }
                    if (code == KeyEvent.KEYCODE_VOLUME_UP) { volFn = false; return true; }
                    return false;
                }
                if (n.equals("onCodePoint")) {
                    if (volFn) {
                        String fseq = fnSeq((Integer) a[0]);
                        if (fseq != null) { sendRaw(adaptCursorSeq(fseq)); return true; }
                    }
                    return false;
                }
                if (n.equals("readControlKey")) {
                    boolean v = ctrlOn;
                    if (v) { ctrlOn = false; refreshToggles(); }
                    return v || volCtrl;
                }
                if (n.equals("readAltKey")) {
                    boolean v = altOn;
                    if (v) { altOn = false; refreshToggles(); }
                    return v;
                }

                Class<?> rt = m.getReturnType();
                if (rt == boolean.class) return false;
                if (rt == int.class) return 0;
                if (rt == float.class) return 0f;
                if (rt == long.class) return 0L;
                return null;
            }
        };
        return Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[]{iface}, h);
    }

    // ============ Sesi ============

    String[] buildEnv() {
        Map<String, String> env = new LinkedHashMap<String, String>(System.getenv());
        env.remove("LD_PRELOAD");
        env.put("HOME", HOME);
        env.put("PREFIX", PREFIX);
        env.put("TMPDIR", PREFIX + "/tmp");
        env.put("PATH", PREFIX + "/bin:/system/bin");
        env.put("LANG", "en_US.UTF-8");
        env.put("TERM", "xterm-256color");
        env.put("COLORTERM", "truecolor");
        env.put("TERMUX_VERSION", "0.118.0");
        env.put("TERMUX_APP_PACKAGE_MANAGER", "apt");
        env.put("NATIVE_LIB_DIR", getApplicationInfo().nativeLibraryDir);

        List<String> list = new ArrayList<String>();
        for (Map.Entry<String, String> e : env.entrySet()) {
            list.add(e.getKey() + "=" + e.getValue());
        }
        return list.toArray(new String[0]);
    }

    TerminalSession addSession(String[] extraArgs) {
        return addSession(extraArgs, "Termux");
    }

    TerminalSession addSession(String[] extraArgs, String name) {
        try {
            List<String> args = new ArrayList<String>();
            args.add("login");
            if (extraArgs != null) for (String s : extraArgs) args.add(s);

            TerminalSession s = new TerminalSession(
                    PREFIX + "/bin/login",
                    HOME,
                    args.toArray(new String[0]),
                    buildEnv(),
                    2000,
                    (TerminalSessionClient) makeClient(TerminalSessionClient.class));
            sessions.add(s);
            tabNames.put(s, name);
            current = sessions.size() - 1;
            attachCurrent();
            refreshService();
            return s;
        } catch (Throwable t) {
            log("\nERROR membuat sesi: " + t + "\n");
            toast("Gagal membuat sesi: " + t);
            return null;
        }
    }

    void attachCurrent() {
        TerminalSession s = curr();
        if (s == null) return;
        progressScroll.setVisibility(View.GONE);
        terminal.attachSession(s);
        terminal.requestFocus();
        terminal.onScreenUpdated();
        refreshTabs();
    }

    void closeCurrent() {
        TerminalSession s = curr();
        if (s != null) s.finishIfRunning();
    }

    void sessionEnded(Object s) {
        int idx = sessions.indexOf(s);
        if (idx >= 0) {
            tabNames.remove(sessions.remove(idx));
            if (current >= sessions.size()) current = sessions.size() - 1;
            else if (idx < current) current--;
        }
        if (sessions.isEmpty()) {
            current = 0;
            try { stopService(new Intent(this, TermService.class)); } catch (Throwable ignored) { }
            finish();
        } else {
            attachCurrent();
            refreshService();
        }
    }

    // ============ Paket siap pakai (Ubuntu + Desktop di dalam APK) ============

    static final int REQ_IMPORT = 2001;
    AlertDialog importDlg;
    String importTitle = "Mengimpor paket";

    boolean hasPayloadAsset() {
        try {
            String[] l = getAssets().list("");
            if (l != null) for (String n : l) if (n.equals("payload.tar.xz")) return true;
        } catch (Exception ignored) { }
        return false;
    }

    void applyAssetPayload() throws Exception {
        log("Memasang paket Termux + Ubuntu dari APK (bisa beberapa menit)...\n");
        InputStream is = getAssets().open("payload.tar.xz", android.content.res.AssetManager.ACCESS_STREAMING);
        applyPayload(is);
        new File(FILES, ".payload_done").createNewFile();
        log("Paket terpasang.\n");
    }

    // Ekstrak paket (tar + xz/gzip/zstd) ke /data/data/com.termux/files lewat tar milik bootstrap.
    void applyPayload(InputStream raw) throws Exception {
        BufferedInputStream src = new BufferedInputStream(raw, 65536);
        src.mark(16);
        byte[] m = new byte[6];
        int got = src.read(m);
        src.reset();
        String dec = "xz -dc";
        if (got >= 2 && (m[0] & 0xFF) == 0x1F && (m[1] & 0xFF) == 0x8B) dec = "gzip -dc";
        else if (got >= 4 && (m[0] & 0xFF) == 0x28 && (m[1] & 0xFF) == 0xB5) dec = "zstd -dc";

        ProcessBuilder pb = new ProcessBuilder(PREFIX + "/bin/bash", "-c",
                dec + " | tar -xpf - -C " + FILES);
        pb.directory(new File(HOME));
        pb.redirectErrorStream(true);
        Map<String, String> env = pb.environment();
        env.put("HOME", HOME);
        env.put("PREFIX", PREFIX);
        env.put("TMPDIR", PREFIX + "/tmp");
        env.put("PATH", PREFIX + "/bin:/system/bin");
        env.remove("LD_PRELOAD");
        final Process p = pb.start();

        final StringBuilder tail = new StringBuilder();
        Thread rd = new Thread(new Runnable() {
            public void run() {
                try {
                    Reader r = new InputStreamReader(p.getInputStream(), "UTF-8");
                    char[] c = new char[2048];
                    int n;
                    while ((n = r.read(c)) > 0) {
                        synchronized (tail) {
                            tail.append(c, 0, n);
                            if (tail.length() > 3000) tail.delete(0, tail.length() - 2000);
                        }
                    }
                } catch (Exception ignored) { }
            }
        });
        rd.start();

        java.io.OutputStream os = p.getOutputStream();
        byte[] buf = new byte[65536];
        long total = 0, nextLog = 50L << 20;
        boolean pipeBroken = false;
        try {
            int n;
            while ((n = src.read(buf)) > 0) {
                os.write(buf, 0, n);
                total += n;
                if (total >= nextLog) {
                    log("  " + (total >> 20) + " MB diproses...\n");
                    nextLog += 50L << 20;
                }
            }
        } catch (java.io.IOException e) {
            pipeBroken = true;
        } finally {
            try { os.close(); } catch (Exception ignored) { }
            try { src.close(); } catch (Exception ignored) { }
        }
        int code = p.waitFor();
        rd.join(3000);
        String msg;
        synchronized (tail) { msg = tail.toString(); }
        if (pipeBroken || !new File(PREFIX, "bin/bash").exists()) {
            throw new Exception("Ekstraksi gagal (kode " + code + "): " + msg);
        }
        if (code != 0) {
            log("  peringatan: selesai dengan kode " + code + "\n" + msg + "\n");
        }
    }

    void importPayload() { pickPayload("Mengimpor paket"); }

    void pickPayload(String title) {
        importTitle = title;
        Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        it.addCategory(Intent.CATEGORY_OPENABLE);
        it.setType("*/*");
        startActivityForResult(it, REQ_IMPORT);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_FONT) { handleFontResult(res, data); return; }
        if (req != REQ_IMPORT || res != RESULT_OK || data == null || data.getData() == null) return;
        final android.net.Uri uri = data.getData();
        importDlg = new AlertDialog.Builder(this)
                .setTitle(importTitle)
                .setMessage("Memulai... jangan tutup aplikasi.")
                .setCancelable(false)
                .create();
        importDlg.show();
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                try {
                    InputStream is = getContentResolver().openInputStream(uri);
                    applyPayload(is);
                    new File(FILES, ".payload_done").createNewFile();
                } catch (Throwable t) {
                    err = String.valueOf(t);
                }
                final String fe = err;
                ui.post(new Runnable() { public void run() {
                    if (importDlg != null) importDlg.dismiss();
                    importDlg = null;
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle(fe == null ? "Impor selesai" : "Impor gagal")
                            .setMessage(fe == null
                                    ? "Tutup semua sesi lalu buka ulang aplikasi."
                                    : fe)
                            .setPositiveButton("OK", null)
                            .show();
                }});
            }
        }).start();
    }

    // Membuat paket dari Termux + Ubuntu + Desktop yang sudah terpasang saat ini.
    void exportPayload() {
        String cmd =
                "echo 'Menyiapkan paket... Tutup sesi Ubuntu yang sedang berjalan dulu.'; "
              + "[ -w /sdcard/Download ] || echo 'PERINGATAN: izinkan akses penyimpanan dulu (menu).'; "
              + "proot-distro login ubuntu -- bash -c 'apt clean; rm -rf /var/lib/apt/lists/* /usr/share/doc/* /usr/share/man/* /tmp/*' ; "
              + "apt clean; rm -rf \"$HOME/.cache\"; "
              + "cd " + FILES + " && "
              + "tar --exclude=usr/tmp --exclude=home/storage --exclude=home/.termux-bridge -cf - usr home | xz -T0 -6 -v > /sdcard/Download/payload.tar.xz; "
              + "echo; ls -lh /sdcard/Download/payload.tar.xz; "
              + "echo 'Selesai. File: Download/payload.tar.xz'; "
              + "exec \"$SHELL\" -l";
        addSession(new String[]{"-c", cmd}, "Ekspor");
        toast("Membuat paket... bisa 10-40 menit, jangan tutup aplikasi.");
    }

    // ============ Layanan latar belakang ============

    void startTermService() {
        try {
            Intent i = new Intent(this, TermService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Throwable ignored) { }
    }

    void refreshService() { startTermService(); }

    boolean toggleWakeLock() {
        boolean on = !prefs.getBoolean("wakelock", true);
        prefs.edit().putBoolean("wakelock", on).apply();
        refreshService();
        return on;
    }

    void batteryOpt() {
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            i.setData(android.net.Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Throwable ignored) {
                toast("Tidak bisa membuka pengaturan baterai");
            }
        }
    }

    void exitAll() {
        Intent i = new Intent(this, TermService.class);
        i.setAction(TermService.ACT_EXIT);
        try {
            startService(i);
        } catch (Throwable t) {
            android.os.Process.killProcess(android.os.Process.myPid());
        }
    }

    // ============ Pintasan layar utama ============

    static String actionOf(Intent it) {
        if (it == null) return null;
        String a = it.getAction();
        if (ACT_UBUNTU.equals(a) || ACT_NEW.equals(a)) return a;
        return null;
    }

    void handleIntent(Intent it) {
        if (it != null && ACT_RUN.equals(it.getAction())) {
            if (sessions.isEmpty()) pendingRun = it;
            else performRun(it);
            return;
        }
        String a = actionOf(it);
        if (a == null) return;
        if (sessions.isEmpty()) { pendingAction = a; return; }
        performAction(a);
    }

    void performAction(String a) {
        if (ACT_UBUNTU.equals(a)) addSession(new String[]{"-c", UBUNTU_CMD}, "Ubuntu");
        else if (ACT_NEW.equals(a)) addSession(null);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    // ============ Tombol volume sebagai Ctrl / Fn ============

    static String fnSeq(int cp) {
        char c = Character.toLowerCase((char) cp);
        switch (c) {
            case 'w': return "\u001b[A";
            case 's': return "\u001b[B";
            case 'd': return "\u001b[C";
            case 'a': return "\u001b[D";
            case 'p': return "\u001b[5~";
            case 'n': return "\u001b[6~";
            case 't': return "\t";
            case 'e': return "\u001b";
            case 'l': return "|";
            case 'u': return "_";
            case 'h': return "~";
            case 'x': return "\u001b[3~";
            case 'i': return "\u001b[2~";
            case '1': return "\u001bOP";
            case '2': return "\u001bOQ";
            case '3': return "\u001bOR";
            case '4': return "\u001bOS";
            case '5': return "\u001b[15~";
            case '6': return "\u001b[17~";
            case '7': return "\u001b[18~";
            case '8': return "\u001b[19~";
            case '9': return "\u001b[20~";
            case '0': return "\u001b[21~";
            default: return null;
        }
    }

    // ============ Alat pengembang ============

    static final String[] DEV_NAMES = {
            "Python", "Node.js", "Git", "Compiler C/C++ (clang, make, cmake)",
            "Neovim", "ripgrep + fzf + tmux"
    };
    static final String[] DEV_TERMUX = {
            "python", "nodejs", "git", "clang make cmake", "neovim", "ripgrep fzf tmux"
    };
    static final String[] DEV_UBUNTU = {
            "python3 python3-pip python3-venv", "nodejs npm", "git",
            "build-essential cmake", "neovim", "ripgrep fzf tmux"
    };

    void devTools() {
        new AlertDialog.Builder(this)
                .setTitle("Pasang di mana?")
                .setItems(new String[]{"Termux", "Ubuntu"}, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) { pickDevTools(which == 1); }
                })
                .show();
    }

    void pickDevTools(final boolean ubuntu) {
        final boolean[] checked = new boolean[DEV_NAMES.length];
        new AlertDialog.Builder(this)
                .setTitle(ubuntu ? "Alat untuk Ubuntu" : "Alat untuk Termux")
                .setMultiChoiceItems(DEV_NAMES, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    public void onClick(DialogInterface d, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton("Pasang", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        StringBuilder pk = new StringBuilder();
                        for (int i = 0; i < checked.length; i++) {
                            if (checked[i]) pk.append(ubuntu ? DEV_UBUNTU[i] : DEV_TERMUX[i]).append(' ');
                        }
                        if (pk.length() == 0) { toast("Tidak ada yang dipilih"); return; }
                        installPackages(ubuntu, pk.toString().trim());
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void installPackages(boolean ubuntu, String pkgs) {
        String cmd;
        if (ubuntu) {
            cmd = "proot-distro login ubuntu -- bash -c 'apt update && DEBIAN_FRONTEND=noninteractive apt install -y "
                    + pkgs + "'";
        } else {
            cmd = "apt update && apt install -y " + pkgs;
        }
        addSession(new String[]{"-c", cmd + "; echo; echo '[Selesai]'; exec \"$SHELL\" -l"}, "Pasang");
    }

    // ============ SSH server ============

    static String sshUser() {
        int uid = android.os.Process.myUid();
        return "u" + (uid / 100000) + "_a" + ((uid % 100000) - 10000);
    }

    static List<String> localIps() {
        List<String> out = new ArrayList<String>();
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> ad = ni.getInetAddresses();
                while (ad.hasMoreElements()) {
                    InetAddress a = ad.nextElement();
                    if (!a.isLoopbackAddress() && a instanceof java.net.Inet4Address) {
                        out.add(a.getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    void sshMenu() {
        new AlertDialog.Builder(this)
                .setTitle("SSH server (port 8022)")
                .setItems(new String[]{"Pasang & mulai SSH", "Hentikan SSH", "Lihat alamat koneksi"},
                        new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int which) {
                                if (which == 0) startSsh();
                                else if (which == 1) stopSsh();
                                else showSshInfo();
                            }
                        })
                .show();
    }

    void startSsh() {
        String cmd = "command -v sshd >/dev/null 2>&1 || { apt update && apt install -y openssh; }; "
                + "echo; echo 'Buat password untuk login SSH:'; passwd; "
                + "pkill sshd 2>/dev/null; "
                + "sshd && echo && echo 'SSH aktif di port 8022.' "
                + "&& echo 'Login dari laptop: ssh -p 8022 " + sshUser() + "@ALAMAT_IP'; "
                + "exec \"$SHELL\" -l";
        addSession(new String[]{"-c", cmd}, "SSH");
    }

    void stopSsh() {
        addSession(new String[]{"-c",
                "pkill sshd 2>/dev/null; echo 'SSH dihentikan.'; exec \"$SHELL\" -l"}, "SSH");
    }

    void showSshInfo() {
        List<String> ips = localIps();
        StringBuilder sb = new StringBuilder();
        if (ips.isEmpty()) {
            sb.append("Tidak ada alamat jaringan. Sambungkan HP ke WiFi dulu.");
        } else {
            sb.append("Dari laptop di WiFi yang sama:\n\n");
            for (String ip : ips) {
                sb.append("ssh -p 8022 ").append(sshUser()).append('@').append(ip).append("\n");
            }
            sb.append("\nPastikan SSH sudah dimulai dan password sudah dibuat.");
        }
        new AlertDialog.Builder(this)
                .setTitle("Alamat SSH")
                .setMessage(sb.toString())
                .setPositiveButton("OK", null)
                .show();
    }

    // ============ Atur tombol ekstra ============

    void editKeys() {
        final EditText et = new EditText(this);
        et.setText(keyLayout);
        et.setTypeface(android.graphics.Typeface.MONOSPACE);
        et.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        et.setMinLines(3);
        et.setGravity(Gravity.TOP | Gravity.START);

        new AlertDialog.Builder(this)
                .setTitle("Atur tombol ekstra")
                .setMessage("Satu baris = satu baris tombol. Pisahkan dengan spasi.\n\n"
                        + "Nama: ESC TAB CTRL ALT ENTER BKSP DELETE INS HOME END PGUP PGDN "
                        + "UP DOWN LEFT RIGHT SPACE COMMA F1..F12\n"
                        + "Ctrl+huruf: C-c C-d C-z C-l\n"
                        + "Tulisan lain dikirim apa adanya, misalnya: | ~ : $ atau git")
                .setView(et)
                .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String t = et.getText().toString().trim();
                        saveKeys(t.length() == 0 ? DEFAULT_KEYS : t);
                    }
                })
                .setNeutralButton("Bawaan", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { saveKeys(DEFAULT_KEYS); }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void saveKeys(String layout) {
        keyLayout = layout;
        prefs.edit().putString("keys", layout).apply();
        rebuildKeys();
    }

    // ============ Skrip penghubung (termux-open, dll.) ============

    void ensureBridgeScripts() {
        try {
            String[] names = getAssets().list("bridge");
            if (names == null) return;
            File bin = new File(PREFIX, "bin");
            for (String n : names) {
                File f = new File(bin, n);
                deleteRecursive(f);
                InputStream is = getAssets().open("bridge/" + n);
                FileOutputStream fo = new FileOutputStream(f);
                try {
                    byte[] b = new byte[8192];
                    int r;
                    while ((r = is.read(b)) > 0) fo.write(b, 0, r);
                } finally {
                    fo.close();
                    is.close();
                }
                Os.chmod(f.getAbsolutePath(), 0700);
            }
        } catch (Throwable ignored) { }
    }

    // ============ Font terminal ============

    static final int REQ_FONT = 2002;
    static final String[][] FONTS = {
            {"JetBrains Mono", "fonts/JetBrainsMono-Regular.ttf"},
            {"DejaVu Sans Mono", "fonts/DejaVuSansMono.ttf"},
            {"IBM Plex Mono", "fonts/IBMPlexMono-Regular.ttf"},
            {"Monospace sistem", null}
    };

    String fontName() {
        int idx = prefs.getInt("fontidx", 0);
        if (idx == 99) return "File sendiri (.ttf)";
        if (idx >= 0 && idx < FONTS.length) return FONTS[idx][0];
        return FONTS[0][0];
    }

    // Harus dipanggil SETELAH setTextSize (renderer baru dibuat di sana).
    void applyFont() {
        android.graphics.Typeface tf = null;
        try {
            int idx = prefs.getInt("fontidx", 0);
            if (idx == 99) {
                File f = new File(FILES, "custom-font.ttf");
                if (f.exists()) tf = android.graphics.Typeface.createFromFile(f);
            } else if (idx >= 0 && idx < FONTS.length && FONTS[idx][1] != null) {
                tf = android.graphics.Typeface.createFromAsset(getAssets(), FONTS[idx][1]);
            }
        } catch (Throwable ignored) { }
        if (tf == null) tf = android.graphics.Typeface.MONOSPACE;
        try { terminal.setTypeface(tf); } catch (Throwable ignored) { }
    }

    void pickFont() {
        String[] items = new String[FONTS.length + 1];
        for (int i = 0; i < FONTS.length; i++) items[i] = FONTS[i][0];
        items[FONTS.length] = "Dari file (.ttf)...";
        new AlertDialog.Builder(this)
                .setTitle("Font terminal")
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == FONTS.length) {
                            Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                            it.addCategory(Intent.CATEGORY_OPENABLE);
                            it.setType("*/*");
                            startActivityForResult(it, REQ_FONT);
                        } else {
                            prefs.edit().putInt("fontidx", which).apply();
                            applyFont();
                        }
                    }
                })
                .show();
    }

    void handleFontResult(int res, Intent data) {
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            InputStream is = getContentResolver().openInputStream(data.getData());
            File f = new File(FILES, "custom-font.ttf");
            FileOutputStream fo = new FileOutputStream(f);
            try {
                byte[] b = new byte[8192];
                int r;
                while ((r = is.read(b)) > 0) fo.write(b, 0, r);
            } finally {
                fo.close();
                is.close();
            }
            android.graphics.Typeface.createFromFile(f);
            prefs.edit().putInt("fontidx", 99).apply();
            applyFont();
            toast("Font diterapkan");
        } catch (Throwable t) {
            toast("Font tidak valid: " + t);
        }
    }

    // ============ Cadangan ============

    String backupCore(String outPath) {
        return "cd " + FILES + " || exit 1; mkdir -p /sdcard/Download; "
                + "items=home; "
                + "R=$(ls -d usr/var/lib/proot-distro/*/ubuntu 2>/dev/null | head -1); "
                + "[ -n \"$R\" ] && [ -d \"$R/root\" ] && items=\"$items $R/root\"; "
                + "[ -n \"$R\" ] && [ -d \"$R/home\" ] && items=\"$items $R/home\"; "
                + "tar --exclude=home/storage --exclude=home/.termux-bridge --exclude=home/.cache "
                + "-czf \"" + outPath + "\" $items";
    }

    void backupNow() {
        String cmd = "out=/sdcard/Download/termux-backup-$(date +%Y%m%d-%H%M).tar.gz; "
                + "echo 'Mencadangkan home Termux dan data Ubuntu...'; "
                + backupCore("$out") + " && "
                + "{ echo; ls -lh \"$out\"; echo 'Selesai. Tersimpan di folder Download.'; } "
                + "|| echo 'GAGAL. Pastikan akses penyimpanan sudah diizinkan.'; "
                + "exec \"$SHELL\" -l";
        addSession(new String[]{"-c", cmd}, "Cadangan");
    }

    void restoreBackup() {
        new AlertDialog.Builder(this)
                .setTitle("Pulihkan cadangan?")
                .setMessage("File cadangan akan menimpa isi home Termux dan data Ubuntu yang sama. "
                        + "Pilih file .tar.gz hasil Cadangkan sekarang.")
                .setPositiveButton("Pilih file", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { pickPayload("Memulihkan cadangan"); }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    boolean toggleAutoBackup() {
        boolean on = !prefs.getBoolean("autobackup", false);
        prefs.edit().putBoolean("autobackup", on).apply();
        if (on) requestStorage();
        return on;
    }

    void maybeAutoBackup() {
        if (!prefs.getBoolean("autobackup", false)) return;
        long last = prefs.getLong("lastbackup", 0);
        if (System.currentTimeMillis() - last < 7L * 24 * 3600 * 1000) return;
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) return;
        new Thread(new Runnable() {
            public void run() {
                try {
                    ProcessBuilder pb = new ProcessBuilder(PREFIX + "/bin/bash", "-c",
                            backupCore("/sdcard/Download/termux-backup-auto.tar.gz"));
                    pb.directory(new File(HOME));
                    pb.redirectErrorStream(true);
                    Map<String, String> env = pb.environment();
                    env.put("HOME", HOME);
                    env.put("PREFIX", PREFIX);
                    env.put("TMPDIR", PREFIX + "/tmp");
                    env.put("PATH", PREFIX + "/bin:/system/bin");
                    env.remove("LD_PRELOAD");
                    Process p = pb.start();
                    java.io.InputStream in = p.getInputStream();
                    byte[] b = new byte[4096];
                    while (in.read(b) > 0) { /* buang output */ }
                    if (p.waitFor() == 0) {
                        prefs.edit().putLong("lastbackup", System.currentTimeMillis()).apply();
                        ui.post(new Runnable() { public void run() {
                            toast("Cadangan otomatis selesai (Download/termux-backup-auto.tar.gz)");
                        }});
                    }
                } catch (Throwable ignored) { }
            }
        }).start();
    }

    // ============ VS Code (code-server di Ubuntu) ============

    static TerminalSession codeSession;
    static String codePass;

    static final String CODE_SETUP =
            "#!/bin/bash\n"
          + "set -e\n"
          + "export DEBIAN_FRONTEND=noninteractive\n"
          + "apt update\n"
          + "apt install -y curl ca-certificates\n"
          + "curl -fsSL https://code-server.dev/install.sh | sh\n"
          + "touch /opt/app-scripts/.code_ok\n"
          + "echo\n"
          + "echo 'VS Code terpasang! Buka lagi dari menu untuk menjalankannya.'\n";

    static final String CODE_START =
            "#!/bin/bash\n"
          + "if ! command -v code-server >/dev/null 2>&1; then\n"
          + "  rm -f /opt/app-scripts/.code_ok\n"
          + "  echo 'VS Code belum terpasang. Buka menu VS Code lagi untuk memasangnya.'\n"
          + "  exit 1\n"
          + "fi\n"
          + "export PASSWORD='@PASS@'\n"
          + "exec code-server --bind-addr 127.0.0.1:8080 --auth password "
          + "--disable-telemetry --disable-update-check /root\n";

    void openCode() {
        File dir = new File(HOME, ".app-scripts");
        dir.mkdirs();
        boolean running = codeSession != null && sessions.contains(codeSession);
        if (!running || codePass == null) codePass = randomPass();
        try {
            writeFile(new File(dir, "code-setup.sh"), CODE_SETUP);
            writeFile(new File(dir, "code-start.sh"), CODE_START.replace("@PASS@", codePass));
        } catch (Exception e) {
            toast("Gagal menulis skrip: " + e);
            return;
        }
        String run = "proot-distro login ubuntu --bind \"$HOME/.app-scripts:/opt/app-scripts\""
                + " -- bash /opt/app-scripts/";
        String tail = "; echo; echo '[Jika muncul error not installed, pasang Ubuntu dulu lewat menu Ubuntu]';"
                + " exec \"$SHELL\" -l";

        if (!new File(dir, ".code_ok").exists()) {
            addSession(new String[]{"-c", run + "code-setup.sh" + tail}, "Pasang VS Code");
            toast("Memasang VS Code (butuh internet, beberapa menit). Setelah selesai, buka menu lagi.");
            return;
        }
        if (!running) {
            codeSession = addSession(new String[]{"-c", run + "code-start.sh" + tail}, "VS Code");
        }
        Intent i = new Intent(this, CodeActivity.class);
        i.putExtra("pass", codePass);
        startActivity(i);
    }

    static String randomPass() {
        String chars = "abcdefghijkmnpqrstuvwxyz23456789";
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 10; i++) sb.append(chars.charAt(r.nextInt(chars.length())));
        return sb.toString();
    }

    static void writeFile(File f, String content) throws Exception {
        FileOutputStream fo = new FileOutputStream(f);
        try {
            fo.write(content.getBytes("UTF-8"));
        } finally {
            fo.close();
        }
    }

    // ============ Responsif ============

    float uiScale() {
        float s = Math.min(fs, 1.2f);
        if (getResources().getConfiguration().smallestScreenWidthDp >= 600) s *= 1.12f;
        return s;
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        density = getResources().getDisplayMetrics().density;
        fs = Math.min(1.3f, Math.max(1f, c.fontScale));
        mode = -1;
        if (root != null) root.post(new Runnable() { public void run() { adaptLayout(); } });
    }

    // ============ Perintah dari layar AI lokal ============

    static TerminalSession aiServerSession;

    void performRun(Intent it) {
        String cmd = it.getStringExtra("cmd");
        String name = it.getStringExtra("name");
        int port = it.getIntExtra("web_port", 0);
        if (cmd == null) return;
        if (port > 0) {
            boolean running = aiServerSession != null && sessions.contains(aiServerSession);
            if (!running) {
                aiServerSession = addSession(new String[]{"-c", cmd}, name == null ? "AI Server" : name);
            } else {
                toast("Server AI sudah berjalan. Tutup tab \"AI Server\" dulu kalau mau ganti model.");
            }
            Intent w = new Intent(this, CodeActivity.class);
            w.putExtra("port", port);
            w.putExtra("title", "llama.cpp");
            w.putExtra("login", false);
<<<<<<< HEAD
            w.putExtra("info", it.getStringExtra("web_info"));
=======
>>>>>>> branch 'main' of https://github.com/Anonimking400/My-Terminal.git
            startActivity(w);
        } else {
            addSession(new String[]{"-c", cmd}, name == null ? "Termux" : name);
        }
    }

    // ============ Akses penyimpanan ============

    void requestStorage() {
        if (Build.VERSION.SDK_INT >= 23) {
            if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    == PackageManager.PERMISSION_GRANTED) {
                setupStorageLinks();
                toast("Akses penyimpanan aktif: lihat ~/storage");
            } else {
                requestPermissions(new String[]{
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
            }
        } else {
            setupStorageLinks();
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_STORAGE) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) {
                setupStorageLinks();
                toast("Akses penyimpanan aktif: lihat ~/storage");
            } else {
                toast("Izin penyimpanan ditolak");
            }
        }
    }

    void setupStorageLinks() {
        try {
            File dir = new File(HOME, "storage");
            deleteRecursive(dir);
            dir.mkdirs();
            link(dir, "shared", Environment.getExternalStorageDirectory());
            link(dir, "downloads", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS));
            link(dir, "dcim", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM));
            link(dir, "pictures", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES));
            link(dir, "music", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC));
            link(dir, "movies", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES));
            link(dir, "documents", Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS));
        } catch (Throwable ignored) { }
    }

    void link(File dir, String name, File target) {
        try {
            Os.symlink(target.getAbsolutePath(), new File(dir, name).getAbsolutePath());
        } catch (Exception ignored) { }
    }

    // ============ Setup & instalasi bootstrap ============

    void setup() {
        try {
            if (!getPackageName().equals("com.termux")) {
                log("ERROR: package name harus com.termux (sekarang: "
                        + getPackageName() + ").\n");
                return;
            }
            if (!new File(PREFIX, "bin/bash").exists()) {
                install();
            }
            if (hasPayloadAsset() && !new File(FILES, ".payload_done").exists()) {
                applyAssetPayload();
            }
            ensureBridgeScripts();
            maybeAutoBackup();
            ui.post(new Runnable() { public void run() {
                addSession(null);
                if (pendingAction != null) {
                    performAction(pendingAction);
                    pendingAction = null;
                }
                if (pendingRun != null) {
                    performRun(pendingRun);
                    pendingRun = null;
                }
                if (!prefs.getBoolean("storageAsked", false)) {
                    prefs.edit().putBoolean("storageAsked", true).apply();
                    requestStorage();
                }
            }});
        } catch (Throwable t) {
            log("\nERROR: " + t + "\n");
        }
    }

    void install() throws Exception {
        log("Memasang bootstrap (hanya pertama kali, tunggu ya)...\n");
        File staging = new File(FILES, "usr-staging");
        deleteRecursive(staging);
        staging.mkdirs();

        String symlinks = "";
        byte[] buf = new byte[65536];
        int count = 0;

        InputStream is = getAssets().open("bootstrap-aarch64.zip");
        ZipInputStream zin = new ZipInputStream(new BufferedInputStream(is));
        try {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                String name = e.getName();

                if (name.equals("SYMLINKS.txt")) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    int n;
                    while ((n = zin.read(buf)) > 0) bo.write(buf, 0, n);
                    symlinks = bo.toString("UTF-8");
                    continue;
                }

                File f = new File(staging, name);
                if (e.isDirectory()) { f.mkdirs(); continue; }
                f.getParentFile().mkdirs();

                FileOutputStream fo = new FileOutputStream(f);
                try {
                    int n;
                    while ((n = zin.read(buf)) > 0) fo.write(buf, 0, n);
                } finally { fo.close(); }

                if (name.startsWith("bin/")
                        || name.startsWith("libexec")
                        || name.startsWith("lib/apt/apt-helper")
                        || name.startsWith("lib/apt/methods")
                        || name.startsWith("etc/termux/termux-bootstrap/second-stage/")) {
                    Os.chmod(f.getAbsolutePath(), 0700);
                }
                if (++count % 500 == 0) log("  " + count + " file...\n");
            }
        } finally { zin.close(); }

        log("Membuat symlink...\n");
        for (String line : symlinks.split("\n")) {
            line = line.trim();
            int i = line.indexOf('\u2190');
            if (i <= 0) continue;
            try {
                File lf = new File(staging, line.substring(i + 1));
                lf.getParentFile().mkdirs();
                Os.symlink(line.substring(0, i), lf.getAbsolutePath());
            } catch (Exception ex) { /* abaikan */ }
        }

        new File(staging, "tmp").mkdirs();
        new File(HOME).mkdirs();

        File prefix = new File(PREFIX);
        deleteRecursive(prefix);
        if (!staging.renameTo(prefix)) throw new Exception("rename usr-staging gagal");

        File ss = new File(PREFIX,
                "etc/termux/termux-bootstrap/second-stage/termux-bootstrap-second-stage.sh");
        if (ss.exists()) {
            log("Konfigurasi tahap 2...\n");
            ProcessBuilder pb = new ProcessBuilder(PREFIX + "/bin/bash", ss.getAbsolutePath());
            pb.directory(new File(HOME));
            pb.redirectErrorStream(true);
            Map<String, String> env = pb.environment();
            env.put("HOME", HOME);
            env.put("PREFIX", PREFIX);
            env.put("TMPDIR", PREFIX + "/tmp");
            env.put("PATH", PREFIX + "/bin:/system/bin");
            env.remove("LD_PRELOAD");
            Process p = pb.start();
            Reader r = new InputStreamReader(p.getInputStream(), "UTF-8");
            char[] c = new char[4096];
            int n;
            while ((n = r.read(c)) > 0) log(new String(c, 0, n));
            log("  selesai, exit code " + p.waitFor() + "\n");
        }
        log("Bootstrap terpasang.\n");
    }

    static boolean isLink(File f) {
        try {
            StructStat st = Os.lstat(f.getAbsolutePath());
            return (st.st_mode & 0170000) == 0120000;
        } catch (Exception e) { return false; }
    }

    static void deleteRecursive(File f) {
        boolean link = isLink(f);
        if (!link && !f.exists()) return;
        if (!link && f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        f.delete();
    }
}
