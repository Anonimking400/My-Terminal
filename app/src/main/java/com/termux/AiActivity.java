package com.termux;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.StatFs;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

/** Pengelola AI lokal: pasang llama.cpp, unduh model GGUF, chat di terminal atau lewat server web. */
public class AiActivity extends Activity {

    static final int LLAMA_PORT = 8081;

    static class Model {
        final String name, repo, pattern, match, desc;
        final int sizeMB;
        final float ramGB;
        final boolean coder;

        Model(String name, String repo, String pattern, String match,
              int sizeMB, float ramGB, boolean coder, String desc) {
            this.name = name;
            this.repo = repo;
            this.pattern = pattern;
            this.match = match;
            this.sizeMB = sizeMB;
            this.ramGB = ramGB;
            this.coder = coder;
            this.desc = desc;
        }
    }

    // Urut dari kecil ke besar. Ukuran file dan kebutuhan RAM adalah perkiraan.
    static final Model[] CATALOG = {
            new Model("Qwen2.5 0.5B", "Qwen/Qwen2.5-0.5B-Instruct-GGUF", "Q4_K_M", "qwen2.5-0.5b",
                    400, 1.0f, false,
                    "Sangat ringan dan cepat. Cocok untuk mencoba dan tugas sederhana, bahkan di HP RAM 3-4 GB."),
            new Model("Gemma 3 1B", "unsloth/gemma-3-1b-it-GGUF", "Q4_K_M", "gemma-3-1b",
                    800, 1.5f, false,
                    "Ringan untuk HP lama (RAM 4 GB). Bagus untuk tanya jawab singkat."),
            new Model("Qwen3 1.7B", "unsloth/Qwen3-1.7B-GGUF", "Q4_K_M", "qwen3-1.7b",
                    1100, 2.0f, false,
                    "Pintar untuk ukurannya dan mengerti bahasa Indonesia. Pilihan seimbang untuk HP RAM 6 GB."),
            new Model("Qwen2.5 Coder 1.5B", "Qwen/Qwen2.5-Coder-1.5B-Instruct-GGUF", "Q4_K_M", "qwen2.5-coder-1.5b",
                    1000, 2.0f, true,
                    "Khusus membantu menulis dan menjelaskan kode."),
            new Model("Llama 3.2 3B", "bartowski/Llama-3.2-3B-Instruct-GGUF", "Q4_K_M", "llama-3.2-3b",
                    2000, 3.0f, false,
                    "Serba bisa dan paling banyak didukung. Cocok untuk HP RAM 8 GB."),
            new Model("Gemma 3 4B", "unsloth/gemma-3-4b-it-GGUF", "Q4_K_M", "gemma-3-4b",
                    2500, 3.5f, false,
                    "Kualitas tinggi dan multibahasa. Untuk HP RAM 8 GB ke atas."),
            new Model("Phi-4 Mini 3.8B", "unsloth/Phi-4-mini-instruct-GGUF", "Q4_K_M", "phi-4-mini",
                    2500, 3.5f, false,
                    "Kuat untuk penalaran dan logika di kelas kecil. Untuk HP RAM 8-12 GB.")
    };

    static final String INSTALL_CMD =
            "apt update && apt install -y llama-cpp curl; echo; "
          + "if command -v llama-cli >/dev/null 2>&1; then echo '[llama.cpp siap dipakai]'; "
          + "else echo '[Gagal memasang. Cek internet lalu coba lagi.]'; fi; "
          + "exec \"$SHELL\" -l";

    float density;
    LinearLayout content;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        density = getResources().getDisplayMetrics().density;
        getWindow().setStatusBarColor(MainActivity.C_SURFACE);
        getWindow().setNavigationBarColor(MainActivity.C_BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MainActivity.C_BG);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(MainActivity.C_SURFACE);
        TextView back = tv("\u2190", 22, MainActivity.C_TEXT, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(ripple(0x00000000, dp(24)));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        bar.addView(back, new LinearLayout.LayoutParams(dp(52), -1));
        bar.addView(tv("AI lokal (llama.cpp)", 18, MainActivity.C_TEXT, true));
        root.addView(bar, new LinearLayout.LayoutParams(-1, dp(52)));

        ScrollView sv = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(12), dp(14), dp(24));
        sv.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuild();
    }

    // ---------- helper tampilan ----------

    int dp(float v) { return Math.round(v * density); }

    Drawable rounded(int fill, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(r);
        return g;
    }

    Drawable ripple(int fill, float r) {
        return new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF),
                rounded(fill, r), rounded(Color.WHITE, r));
    }

    TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        c.setBackground(rounded(MainActivity.C_SURFACE, dp(14)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        content.addView(c, lp);
        return c;
    }

    void section(String title) {
        TextView t = tv(title, 11, MainActivity.C_ACCENT, true);
        t.setLetterSpacing(0.12f);
        t.setPadding(dp(4), dp(14), dp(4), dp(8));
        content.addView(t);
    }

    TextView button(String label, int fill, int textColor, View.OnClickListener l) {
        TextView t = tv(label, 13, textColor, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), 0, dp(14), 0);
        t.setBackground(ripple(fill, dp(10)));
        t.setOnClickListener(l);
        return t;
    }

    LinearLayout buttonRow(LinearLayout parent) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        parent.addView(r, lp);
        return r;
    }

    void addBtn(LinearLayout row, String label, int fill, int textColor, View.OnClickListener l) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(38));
        lp.rightMargin = dp(8);
        row.addView(button(label, fill, textColor, l), lp);
    }

    // ---------- data perangkat ----------

    long totalRam() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.totalMem;
    }

    long freeSpace() {
        try {
            return new StatFs(MainActivity.FILES).getAvailableBytes();
        } catch (Throwable t) {
            return 0;
        }
    }

    static String gb(long bytes) {
        return String.format(Locale.US, "%.1f GB", bytes / 1073741824.0);
    }

    static String sizeText(long bytes) {
        if (bytes >= 1073741824L) return gb(bytes);
        return String.format(Locale.US, "%d MB", bytes / 1048576L);
    }

    int threads() {
        int c = Runtime.getRuntime().availableProcessors();
        return Math.max(2, Math.min(6, c / 2));
    }

    File modelsDir() { return new File(MainActivity.HOME, "models"); }

    File findInstalled(Model m) {
        File[] fs = modelsDir().listFiles();
        if (fs == null) return null;
        for (File f : fs) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (n.endsWith(".gguf") && n.contains(m.match)) return f;
        }
        return null;
    }

    // "ok" | "berat" | "besar"
    String fit(Model m, long totalRam) {
        double need = m.ramGB * 1073741824.0;
        if (need <= totalRam * 0.55) return "ok";
        if (need <= totalRam * 0.75) return "berat";
        return "besar";
    }

    Model recommend(long totalRam) {
        Model best = null;
        for (Model m : CATALOG) {
            if (!m.coder && fit(m, totalRam).equals("ok")) best = m;
        }
        return best;
    }

    static String q(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    // ---------- isi layar ----------

    void rebuild() {
        content.removeAllViews();
        long total = totalRam();
        long free = freeSpace();
        boolean engine = new File(MainActivity.PREFIX, "bin/llama-cli").exists();
        Model rec = recommend(total);

        LinearLayout box = card();
        box.addView(tv("PERANGKATMU", 11, MainActivity.C_ACCENT, true));
        TextView t1 = tv("RAM " + gb(total) + "   \u2022   Ruang kosong " + gb(free), 14, MainActivity.C_TEXT, false);
        t1.setPadding(0, dp(6), 0, 0);
        box.addView(t1);
        TextView t2 = tv("Mesin llama.cpp: " + (engine ? "terpasang" : "belum terpasang"),
                14, engine ? MainActivity.C_ACCENT : MainActivity.C_RED, false);
        t2.setPadding(0, dp(4), 0, 0);
        box.addView(t2);
        if (rec != null) {
            TextView t3 = tv("\u2605 Rekomendasi untuk HP-mu: " + rec.name, 14, MainActivity.C_TEXT, true);
            t3.setPadding(0, dp(4), 0, 0);
            box.addView(t3);
        }
        LinearLayout r0 = buttonRow(box);
        addBtn(r0, engine ? "Perbarui llama.cpp" : "Pasang llama.cpp",
                MainActivity.C_ACCENT, MainActivity.C_BG, new View.OnClickListener() {
                    public void onClick(View v) { run("Pasang llama.cpp", INSTALL_CMD, 0); }
                });

        section("REKOMENDASI MODEL");
        for (Model m : CATALOG) modelCard(m, total, rec);

        section("MODEL TERPASANG");
        File[] files = modelsDir().listFiles();
        boolean any = false;
        if (files != null) {
            Arrays.sort(files, new Comparator<File>() {
                public int compare(File a, File b) { return a.getName().compareToIgnoreCase(b.getName()); }
            });
            for (File f : files) {
                if (!f.getName().toLowerCase(Locale.ROOT).endsWith(".gguf")) continue;
                any = true;
                installedCard(f);
            }
        }
        if (!any) {
            LinearLayout c = card();
            c.addView(tv("Belum ada model. Unduh salah satu dari daftar di atas.", 13, MainActivity.C_DIM, false));
        }

        section("TAMBAH DARI LINK");
        LinearLayout add = card();
        final EditText et = new EditText(this);
        et.setHint("Link .gguf atau  user/repo:Q4_K_M");
        et.setHintTextColor(MainActivity.C_DIM);
        et.setTextColor(MainActivity.C_TEXT);
        et.setTextSize(13);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        add.addView(et);
        LinearLayout r1 = buttonRow(add);
        addBtn(r1, "Unduh", MainActivity.C_CHIP, MainActivity.C_TEXT, new View.OnClickListener() {
            public void onClick(View v) { downloadCustom(et.getText().toString().trim()); }
        });

        LinearLayout note = card();
        TextView nt = tv("Catatan: model berjalan di CPU HP, jadi lebih lambat dari layanan AI online. "
                + "Sebagai gambaran, uji llama.cpp Termux di Pixel 9 Pro memberi sekitar 4-5 token/detik "
                + "untuk model 3B; model yang lebih kecil lebih cepat. Baterai cepat habis dan HP bisa hangat. "
                + "Model disimpan di folder ~/models dan memakai ruang penyimpanan aplikasi. "
                + "Server web hanya aktif di HP ini (127.0.0.1).", 12, MainActivity.C_DIM, false);
        note.addView(nt);
    }

    void modelCard(final Model m, long total, Model rec) {
        LinearLayout c = card();

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = tv(m.name, 16, MainActivity.C_TEXT, true);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));

        String f = fit(m, total);
        String badge;
        int badgeColor;
        if (m == rec) { badge = "\u2605 Rekomendasi"; badgeColor = MainActivity.C_ACCENT; }
        else if (f.equals("ok")) { badge = "\u2713 Cocok"; badgeColor = MainActivity.C_ACCENT; }
        else if (f.equals("berat")) { badge = "\u26A0 Berat"; badgeColor = 0xFFFFB74D; }
        else { badge = "\u2715 Terlalu besar"; badgeColor = MainActivity.C_RED; }
        head.addView(tv(badge, 12, badgeColor, true));
        c.addView(head);

        TextView meta = tv("\u2248 " + (m.sizeMB >= 1000
                        ? String.format(Locale.US, "%.1f GB", m.sizeMB / 1000.0) : m.sizeMB + " MB")
                        + "   \u2022   RAM \u2248 " + String.format(Locale.US, "%.1f", m.ramGB) + " GB",
                12, MainActivity.C_DIM, false);
        meta.setPadding(0, dp(2), 0, dp(4));
        c.addView(meta);
        c.addView(tv(m.desc, 13, MainActivity.C_TEXT, false));

        LinearLayout row = buttonRow(c);
        final File inst = findInstalled(m);
        if (inst != null) {
            addBtn(row, "Chat", MainActivity.C_ACCENT, MainActivity.C_BG, new View.OnClickListener() {
                public void onClick(View v) { chat(inst); }
            });
            addBtn(row, "Server web", MainActivity.C_CHIP, MainActivity.C_TEXT, new View.OnClickListener() {
                public void onClick(View v) { server(inst); }
            });
        } else {
            addBtn(row, "Unduh", MainActivity.C_ACCENT, MainActivity.C_BG, new View.OnClickListener() {
                public void onClick(View v) { download(m.repo, m.pattern, m.name); }
            });
        }
    }

    void installedCard(final File f) {
        LinearLayout c = card();
        c.addView(tv(f.getName(), 14, MainActivity.C_TEXT, true));
        TextView sz = tv(sizeText(f.length()), 12, MainActivity.C_DIM, false);
        sz.setPadding(0, dp(2), 0, 0);
        c.addView(sz);
        LinearLayout row = buttonRow(c);
        addBtn(row, "Chat", MainActivity.C_ACCENT, MainActivity.C_BG, new View.OnClickListener() {
            public void onClick(View v) { chat(f); }
        });
        addBtn(row, "Server web", MainActivity.C_CHIP, MainActivity.C_TEXT, new View.OnClickListener() {
            public void onClick(View v) { server(f); }
        });
        addBtn(row, "Hapus", MainActivity.C_CHIP, MainActivity.C_RED, new View.OnClickListener() {
            public void onClick(View v) { confirmDelete(f); }
        });
    }

    void confirmDelete(final File f) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus model?")
                .setMessage(f.getName() + "\n(" + sizeText(f.length()) + ")")
                .setPositiveButton("Hapus", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        f.delete();
                        rebuild();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ---------- aksi ----------

    String guard() {
        return "command -v llama-cli >/dev/null 2>&1 || { "
                + "echo 'llama.cpp belum terpasang. Buka AI lokal lalu pilih Pasang llama.cpp.'; "
                + "exec \"$SHELL\" -l; }; ";
    }

    void chat(File f) {
        String cmd = guard()
                + "llama-cli -m " + q(f.getAbsolutePath()) + " -c 4096 -t " + threads() + " -cnv; "
                + "echo; echo '[Chat selesai]'; exec \"$SHELL\" -l";
        run("AI Chat", cmd, 0);
    }

    void server(File f) {
        String cmd = guard()
                + "echo 'Server AI di http://127.0.0.1:" + LLAMA_PORT + "'; "
                + "llama-server -m " + q(f.getAbsolutePath()) + " --host 127.0.0.1 --port " + LLAMA_PORT
                + " -c 4096 -t " + threads() + "; "
                + "echo; echo '[Server berhenti]'; exec \"$SHELL\" -l";
        run("AI Server", cmd, LLAMA_PORT);
    }

    boolean ensureScript() {
        try {
            File dir = new File(MainActivity.HOME, ".app-scripts");
            dir.mkdirs();
            File out = new File(dir, "ai-download.sh");
            InputStream is = getAssets().open("ai/ai-download.sh");
            FileOutputStream fo = new FileOutputStream(out);
            try {
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) > 0) fo.write(buf, 0, n);
            } finally {
                fo.close();
                is.close();
            }
            return true;
        } catch (Exception e) {
            Toast.makeText(this, "Gagal menyiapkan skrip unduh: " + e, Toast.LENGTH_LONG).show();
            return false;
        }
    }

    void download(String repoOrUrl, String pattern, String label) {
        if (!ensureScript()) return;
        String cmd = "bash " + q(MainActivity.HOME + "/.app-scripts/ai-download.sh") + " " + q(repoOrUrl)
                + (pattern != null ? " " + q(pattern) : "")
                + "; echo; echo '[Selesai]'; exec \"$SHELL\" -l";
        run("Unduh " + label, cmd, 0);
    }

    void downloadCustom(String s) {
        if (s.length() == 0) {
            Toast.makeText(this, "Isi dulu link atau nama repo", Toast.LENGTH_SHORT).show();
            return;
        }
        if (s.startsWith("http")) {
            download(s, null, "model");
        } else if (s.contains("/")) {
            String repo = s, pat = "Q4_K_M";
            int c = s.indexOf(':');
            if (c > 0) {
                repo = s.substring(0, c);
                pat = s.substring(c + 1);
            }
            download(repo, pat, repo);
        } else {
            Toast.makeText(this, "Format: link .gguf atau user/repo:Q4_K_M", Toast.LENGTH_LONG).show();
        }
    }

    // Jalankan perintah di tab terminal baru (lewat MainActivity).
    void run(String tab, String cmd, int webPort) {
        Intent i = new Intent(this, MainActivity.class);
        i.setAction(MainActivity.ACT_RUN);
        i.putExtra("name", tab);
        i.putExtra("cmd", cmd);
        if (webPort > 0) i.putExtra("web_port", webPort);
        startActivity(i);
    }
}
