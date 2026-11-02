package com.termux;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.StrictMode;
import android.os.Vibrator;
import android.util.Base64;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.SecureRandom;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Layanan latar belakang:
 *  - notifikasi permanen + wake lock supaya sesi terminal tidak dimatikan Android
 *  - penghubung lokal (localhost + token) untuk termux-open, termux-clipboard-*, dll.
 */
public class TermService extends Service {

    static final String CHANNEL = "term_service";
    static final String ACT_EXIT = "com.termux.EXIT";
    static final int NOTIF_ID = 1;

    final Handler ui = new Handler(Looper.getMainLooper());
    PowerManager.WakeLock wakeLock;
    ServerSocket server;
    volatile String token = "";

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        startBridge();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACT_EXIT.equals(intent.getAction())) {
            shutdownAll();
            return START_NOT_STICKY;
        }
        startForeground(NOTIF_ID, buildNotification());
        applyWakeLock();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Exception ignored) { }
        try { if (server != null) server.close(); } catch (Exception ignored) { }
        super.onDestroy();
    }

    void shutdownAll() {
        try { stopForeground(true); } catch (Exception ignored) { }
        stopSelf();
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    // ---------- Notifikasi & wake lock ----------

    void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Sesi terminal",
                    NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }
    }

    Notification buildNotification() {
        int n = MainActivity.sessions.size();

        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, 0);

        Intent exit = new Intent(this, TermService.class);
        exit.setAction(ACT_EXIT);
        PendingIntent pe = PendingIntent.getService(this, 1, exit, 0);

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, CHANNEL);
        else b = new Notification.Builder(this);

        b.setContentTitle("Terminal berjalan")
         .setContentText(n + " sesi aktif")
         .setSmallIcon(R.drawable.ic_stat)
         .setContentIntent(pi)
         .setOngoing(true)
         .addAction(0, "Keluar", pe);
        return b.build();
    }

    void applyWakeLock() {
        boolean want = getSharedPreferences("term", MODE_PRIVATE).getBoolean("wakelock", true);
        try {
            if (wakeLock == null) {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "term:service");
                wakeLock.setReferenceCounted(false);
            }
            if (want && !wakeLock.isHeld()) wakeLock.acquire();
            if (!want && wakeLock.isHeld()) wakeLock.release();
        } catch (Exception ignored) { }
    }

    // ---------- Penghubung terminal -> aplikasi ----------

    void startBridge() {
        try {
            server = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
            byte[] r = new byte[16];
            new SecureRandom().nextBytes(r);
            StringBuilder sb = new StringBuilder();
            for (byte x : r) sb.append(String.format("%02x", x & 0xFF));
            token = sb.toString();

            File d = new File(MainActivity.HOME, ".termux-bridge");
            d.mkdirs();
            writeText(new File(d, "port"), String.valueOf(server.getLocalPort()));
            writeText(new File(d, "token"), token);

            new Thread(new Runnable() {
                public void run() { acceptLoop(); }
            }).start();
        } catch (Exception ignored) { }
    }

    static void writeText(File f, String s) throws Exception {
        FileOutputStream fo = new FileOutputStream(f);
        try { fo.write(s.getBytes("UTF-8")); } finally { fo.close(); }
    }

    void acceptLoop() {
        while (server != null && !server.isClosed()) {
            try {
                final Socket s = server.accept();
                new Thread(new Runnable() {
                    public void run() { handle(s); }
                }).start();
            } catch (Exception e) {
                return;
            }
        }
    }

    void handle(Socket s) {
        try {
            s.setSoTimeout(5000);
            BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
            String tk = br.readLine();
            String line = br.readLine();
            if (tk == null || line == null || !tk.equals(token)) return;

            String[] p = line.trim().split(" ");
            String cmd = p[0];
            String arg = "";
            if (p.length > 1) {
                try { arg = new String(Base64.decode(p[1], Base64.DEFAULT), "UTF-8"); }
                catch (Exception e) { arg = p[1]; }
            }
            String reply = dispatch(cmd, arg);
            if (reply != null) {
                OutputStream os = s.getOutputStream();
                os.write(reply.getBytes("UTF-8"));
                os.flush();
            }
        } catch (Exception ignored) {
        } finally {
            try { s.close(); } catch (Exception ignored) { }
        }
    }

    String dispatch(String cmd, final String arg) throws Exception {
        final Context ctx = getApplicationContext();

        if (cmd.equals("OPEN_URL")) {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(arg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startSafe(i);
            return null;
        }
        if (cmd.equals("OPEN_FILE")) {
            File f = new File(arg);
            try {
                StrictMode.class.getMethod("disableDeathOnFileUriExposure").invoke(null);
            } catch (Throwable ignored) { }
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Uri.fromFile(f), mimeFor(f.getName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startSafe(i);
            return null;
        }
        if (cmd.equals("CLIP_SET")) {
            ui.post(new Runnable() { public void run() {
                try {
                    ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("", arg));
                } catch (Exception ignored) { }
            }});
            return null;
        }
        if (cmd.equals("CLIP_GET")) {
            final String[] res = new String[1];
            final CountDownLatch latch = new CountDownLatch(1);
            ui.post(new Runnable() { public void run() {
                try {
                    ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    ClipData cd = cm.getPrimaryClip();
                    if (cd != null && cd.getItemCount() > 0) {
                        res[0] = cd.getItemAt(0).coerceToText(ctx).toString();
                    }
                } catch (Exception ignored) {
                } finally {
                    latch.countDown();
                }
            }});
            latch.await(3, TimeUnit.SECONDS);
            String t = res[0] == null ? "" : res[0];
            return Base64.encodeToString(t.getBytes("UTF-8"), Base64.NO_WRAP) + "\n";
        }
        if (cmd.equals("TOAST")) {
            ui.post(new Runnable() { public void run() {
                Toast.makeText(ctx, arg, Toast.LENGTH_LONG).show();
            }});
            return null;
        }
        if (cmd.equals("VIBRATE")) {
            long ms = 300;
            try { ms = Long.parseLong(arg.trim()); } catch (Exception ignored) { }
            Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(Math.max(1, Math.min(5000, ms)));
            return null;
        }
        if (cmd.equals("SHARE")) {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_TEXT, arg);
            Intent chooser = Intent.createChooser(send, "Bagikan lewat");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startSafe(chooser);
            return null;
        }
        return null;
    }

    void startSafe(final Intent i) {
        ui.post(new Runnable() { public void run() {
            try {
                startActivity(i);
            } catch (Exception e) {
                Toast.makeText(getApplicationContext(),
                        "Tidak ada aplikasi untuk membuka ini", Toast.LENGTH_SHORT).show();
            }
        }});
    }

    static String mimeFor(String name) {
        int dot = name.lastIndexOf('.');
        String ext = dot >= 0 ? name.substring(dot + 1).toLowerCase() : "";
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return m == null ? "*/*" : m;
    }
}
