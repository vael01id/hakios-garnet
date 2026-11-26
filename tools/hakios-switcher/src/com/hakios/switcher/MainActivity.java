package com.hakios.switcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private TextView valRoot, valRec, valSys, valVar, valClock, footerLog;
    private View btnBootIos, btnEnableDual, btnRestoreRec, btnFastboot, btnResetVar, btnRefresh;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable roundedBox(int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) {
            gd.setStroke(dp(1), strokeColor);
        }
        return gd;
    }

    private LinearLayout makeStatusRow(String label, TextView[] holder) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(7), 0, dp(7));
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView left = new TextView(this);
        left.setText(label);
        left.setTextColor(Color.parseColor("#98A2B3"));
        left.setTextSize(14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(left, lp);

        TextView right = new TextView(this);
        right.setText("Memeriksa...");
        right.setTextColor(Color.parseColor("#E4E7EC"));
        right.setTextSize(14);
        right.setTypeface(Typeface.DEFAULT_BOLD);
        right.setGravity(Gravity.END);
        row.addView(right);
        holder[0] = right;
        return row;
    }

    private TextView makeButton(String title, String subtitle, int bgColor, int strokeColor, int titleColor, View.OnClickListener onClick) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(roundedBox(bgColor, strokeColor, 16));
        box.setPadding(dp(18), dp(15), dp(18), dp(15));
        box.setClickable(true);
        box.setFocusable(true);
        box.setOnClickListener(onClick);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(titleColor);
        tvTitle.setTextSize(16);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(tvTitle);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView tvSub = new TextView(this);
            tvSub.setText(subtitle);
            tvSub.setTextColor(Color.parseColor("#C7D0DF"));
            tvSub.setTextSize(12);
            tvSub.setPadding(0, dp(3), 0, 0);
            box.addView(tvSub);
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        box.setLayoutParams(lp);
        // Attach parent view via tag trick not needed; return wrapper through container helper
        tvTitle.setTag(box);
        return tvTitle;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0B0D12"));
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(42), dp(20), dp(28));
        scroll.addView(root);

        // Header
        TextView title = new TextView(this);
        title.setText("HakiOS Switcher");
        title.setTextColor(Color.WHITE);
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("POCO X6 5G (garnet)  •  iOS 16.5 Split-Storage Dual-Boot");
        subtitle.setTextColor(Color.parseColor("#8B95A7"));
        subtitle.setTextSize(13);
        subtitle.setPadding(0, dp(4), 0, dp(18));
        root.addView(subtitle);

        // Status Card
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundedBox(Color.parseColor("#151923"), Color.parseColor("#252C3B"), 18));
        card.setPadding(dp(18), dp(14), dp(18), dp(14));

        TextView cardHdr = new TextView(this);
        cardHdr.setText("STATUS SISTEM");
        cardHdr.setTextColor(Color.parseColor("#6E7B91"));
        cardHdr.setTextSize(11);
        cardHdr.setTypeface(Typeface.DEFAULT_BOLD);
        cardHdr.setPadding(0, 0, 0, dp(6));
        card.addView(cardHdr);

        TextView[] h = new TextView[1];
        card.addView(makeStatusRow("Akses Root (MagiskSU)", h)); valRoot = h[0];
        card.addView(makeStatusRow("Mode recovery_a", h)); valRec = h[0];
        card.addView(makeStatusRow("iOS UFS (cust + opcust)", h)); valSys = h[0];
        card.addView(makeStatusRow("Data iOS (rawdump)", h)); valVar = h[0];
        card.addView(makeStatusRow("Sync Jam Android -> iOS", h)); valClock = h[0];
        valClock.setText("Otomatis saat Boot");
        valClock.setTextColor(Color.parseColor("#30D158"));

        root.addView(card);

        // Primary CTA: Boot to iOS 16.5
        TextView section1 = new TextView(this);
        section1.setText("DUAL-BOOT");
        section1.setTextColor(Color.parseColor("#6E7B91"));
        section1.setTextSize(11);
        section1.setTypeface(Typeface.DEFAULT_BOLD);
        section1.setPadding(dp(4), dp(20), 0, dp(2));
        root.addView(section1);

        TextView tBoot = makeButton(
            "Boot ke iOS 16.5",
            "Sync jam real-time Android lalu reboot langsung ke iOS tanpa PC. Untuk balik ke Android, tahan tombol Power 10 detik.",
            Color.parseColor("#0A84FF"), Color.parseColor("#389CFF"), Color.WHITE,
            v -> confirmAndRun(
                "Boot ke iOS 16.5?",
                "Jam real-time Android akan disinkronkan ke iOS dan HP akan reboot ke iOS 16.5.\n\nUntuk kembali ke OxygenOS 16 kapan saja, cukup tahan tombol Power ~10 detik.",
                "Boot ke iOS",
                () -> RootOps.bootToIos(this)
            )
        );
        btnBootIos = (View) tBoot.getTag();
        root.addView(btnBootIos);

        // Recovery & Maintenance section
        TextView section2 = new TextView(this);
        section2.setText("PENGATURAN RECOVERY & UTILITAS");
        section2.setTextColor(Color.parseColor("#6E7B91"));
        section2.setTextSize(11);
        section2.setTypeface(Typeface.DEFAULT_BOLD);
        section2.setPadding(dp(4), dp(22), 0, dp(2));
        root.addView(section2);

        TextView tEnable = makeButton(
            "Aktifkan Trigger HakiOS di recovery_a",
            "Pasang garnet-dualboot.img agar kombinasi tombol Vol Up + Power juga langsung masuk iOS.",
            Color.parseColor("#182030"), Color.parseColor("#2A364F"), Color.parseColor("#E8EEF9"),
            v -> confirmAndRun(
                "Aktifkan Trigger Dual-Boot?",
                "Memasang garnet-dualboot.img (2.51 MiB) ke recovery_a. boot_a Android dan userdata 199 GB tetap 100% utuh.",
                "Aktifkan",
                RootOps::enableDualBootTrigger
            )
        );
        btnEnableDual = (View) tEnable.getTag();
        root.addView(btnEnableDual);

        TextView tRestore = makeButton(
            "Restore Original Recovery",
            "Kembalikan recovery_a asli dari backup (100 MiB) jika butuh masuk TWRP / OrangeFox / Recovery bawaan.",
            Color.parseColor("#182030"), Color.parseColor("#2A364F"), Color.parseColor("#E8EEF9"),
            v -> confirmAndRun(
                "Restore Recovery Asli?",
                "Mengembalikan backup /data/adb/hakios/recovery_a_orig.img ke recovery_a.",
                "Restore",
                RootOps::restoreOriginalRecovery
            )
        );
        btnRestoreRec = (View) tRestore.getTag();
        root.addView(btnRestoreRec);

        TextView tFb = makeButton(
            "Reboot ke Fastboot Mode",
            "Masuk bootloader Fastboot untuk update payload atau debugging dari PC.",
            Color.parseColor("#151923"), Color.parseColor("#252C3B"), Color.parseColor("#D0D7E3"),
            v -> confirmAndRun(
                "Reboot ke Fastboot?",
                "HP akan reboot ke mode Fastboot (bootloader).",
                "Reboot Fastboot",
                RootOps::rebootFastboot
            )
        );
        btnFastboot = (View) tFb.getTag();
        root.addView(btnFastboot);

        TextView tReset = makeButton(
            "Reset Data iOS (/private/var)",
            "Hapus data iOS saja di rawdump (300 MiB) agar iOS mulai fresh di boot berikutnya. Data Android tidak tersentuh.",
            Color.parseColor("#231417"), Color.parseColor("#5C232A"), Color.parseColor("#FF6B6B"),
            v -> confirmDoubleReset()
        );
        btnResetVar = (View) tReset.getTag();
        root.addView(btnResetVar);

        TextView tRefresh = makeButton(
            "Refresh Status",
            null,
            Color.parseColor("#151923"), Color.parseColor("#252C3B"), Color.parseColor("#98A2B3"),
            v -> refreshStatus()
        );
        btnRefresh = (View) tRefresh.getTag();
        root.addView(btnRefresh);

        footerLog = new TextView(this);
        footerLog.setText("Tips: Tambahkan tile 'Boot iOS 16.5' di Quick Settings panel notifikasi OxygenOS untuk akses 1-swipe!");
        footerLog.setTextColor(Color.parseColor("#667085"));
        footerLog.setTextSize(12);
        footerLog.setPadding(dp(4), dp(18), dp(4), dp(8));
        root.addView(footerLog);

        setContentView(scroll);
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void refreshStatus() {
        bg.execute(() -> {
            RootOps.Status st = RootOps.probeStatus();
            ui.post(() -> {
                valRoot.setText(st.hasRoot ? "Aktif (uid=0, slot " + st.slot + ")" : "Ditolak");
                valRoot.setTextColor(Color.parseColor(st.hasRoot ? "#30D158" : "#FF453A"));

                valRec.setText(st.recoveryMode);
                if ("HakiOS Dual-Boot Active".equals(st.recoveryMode)) {
                    valRec.setTextColor(Color.parseColor("#30D158"));
                } else if ("Original Recovery".equals(st.recoveryMode)) {
                    valRec.setTextColor(Color.parseColor("#FF9F0A"));
                } else {
                    valRec.setTextColor(Color.parseColor("#E4E7EC"));
                }

                boolean allSys = st.systemReady && st.payloadReady;
                valSys.setText(allSys ? "Siap (APFS + XNUP)" : "Belum Lengkap");
                valSys.setTextColor(Color.parseColor(allSys ? "#30D158" : "#FF453A"));

                valVar.setText(st.varState);
                valVar.setTextColor(Color.parseColor(st.varState.startsWith("Aktif") ? "#30D158" : "#FF9F0A"));

                if (!st.detail.isEmpty()) {
                    footerLog.setText(st.detail);
                }
            });
        });
    }

    private interface Op {
        String run();
    }

    private void confirmAndRun(String title, String msg, String okText, Op op) {
        new AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setNegativeButton("Batal", null)
            .setPositiveButton(okText, (d, w) -> {
                Toast.makeText(this, "Memproses...", Toast.LENGTH_SHORT).show();
                bg.execute(() -> {
                    String err = op.run();
                    ui.post(() -> {
                        if (err != null) {
                            new AlertDialog.Builder(this)
                                .setTitle("Gagal")
                                .setMessage(err)
                                .setPositiveButton("OK", null)
                                .show();
                        } else {
                            Toast.makeText(this, "Berhasil!", Toast.LENGTH_SHORT).show();
                            refreshStatus();
                        }
                    });
                });
            })
            .show();
    }

    private void confirmDoubleReset() {
        new AlertDialog.Builder(this)
            .setTitle("Reset Data iOS (/private/var)?")
            .setMessage("Semua catatan, setting Wi-Fi, dan file di dalam iOS (rawdump 300 MiB) akan dihapus. Data Android (199 GB) tetap 100% aman.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Lanjut", (d, w) -> confirmAndRun(
                "Konfirmasi Terakhir",
                "Yakin ingin menghapus partisi data iOS (rawdump) sekarang?",
                "Ya, Reset iOS",
                RootOps::resetIosUserData
            ))
            .show();
    }
}
