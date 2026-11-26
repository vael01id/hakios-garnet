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
        right.setText("Checking...");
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
        cardHdr.setText("SYSTEM STATUS");
        cardHdr.setTextColor(Color.parseColor("#6E7B91"));
        cardHdr.setTextSize(11);
        cardHdr.setTypeface(Typeface.DEFAULT_BOLD);
        cardHdr.setPadding(0, 0, 0, dp(6));
        card.addView(cardHdr);

        TextView[] h = new TextView[1];
        card.addView(makeStatusRow("Root Access (MagiskSU)", h)); valRoot = h[0];
        card.addView(makeStatusRow("recovery_a Mode", h)); valRec = h[0];
        card.addView(makeStatusRow("iOS UFS (cust + opcust)", h)); valSys = h[0];
        card.addView(makeStatusRow("iOS Data (rawdump)", h)); valVar = h[0];
        card.addView(makeStatusRow("Clock Sync (Android -> iOS)", h)); valClock = h[0];
        valClock.setText("Auto on Boot");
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
            "Boot to iOS 16.5",
            "Syncs live Android time and reboots directly into iOS without a PC. Hold Power for 10s anytime to return to Android.",
            Color.parseColor("#0A84FF"), Color.parseColor("#389CFF"), Color.WHITE,
            v -> confirmAndRun(
                "Boot to iOS 16.5?",
                "Your live Android clock will be synced to iOS and the device will reboot into iOS 16.5.\n\nHold the Power button for ~10 seconds anytime to return to Android.",
                "Boot to iOS",
                () -> RootOps.bootToIos(this)
            )
        );
        btnBootIos = (View) tBoot.getTag();
        root.addView(btnBootIos);

        // Recovery & Maintenance section
        TextView section2 = new TextView(this);
        section2.setText("RECOVERY & UTILITIES");
        section2.setTextColor(Color.parseColor("#6E7B91"));
        section2.setTextSize(11);
        section2.setTypeface(Typeface.DEFAULT_BOLD);
        section2.setPadding(dp(4), dp(22), 0, dp(2));
        root.addView(section2);

        TextView tEnable = makeButton(
            "Enable HakiOS Trigger on recovery_a",
            "Flash garnet-dualboot.img to recovery_a so Vol Up + Power also boots directly into iOS.",
            Color.parseColor("#182030"), Color.parseColor("#2A364F"), Color.parseColor("#E8EEF9"),
            v -> confirmAndRun(
                "Enable Dual-Boot Trigger?",
                "Flashes garnet-dualboot.img (2.51 MiB) to recovery_a. Android boot_a and 199 GB userdata remain 100% untouched.",
                "Enable",
                RootOps::enableDualBootTrigger
            )
        );
        btnEnableDual = (View) tEnable.getTag();
        root.addView(btnEnableDual);

        TextView tRestore = makeButton(
            "Restore Original Recovery",
            "Restore the original 100 MiB recovery_a backup when you need TWRP, OrangeFox, or stock recovery.",
            Color.parseColor("#182030"), Color.parseColor("#2A364F"), Color.parseColor("#E8EEF9"),
            v -> confirmAndRun(
                "Restore Original Recovery?",
                "Restores /data/adb/hakios/recovery_a_orig.img back to recovery_a.",
                "Restore",
                RootOps::restoreOriginalRecovery
            )
        );
        btnRestoreRec = (View) tRestore.getTag();
        root.addView(btnRestoreRec);

        TextView tFb = makeButton(
            "Reboot to Fastboot Mode",
            "Enter bootloader Fastboot mode for PC payload updates or debugging.",
            Color.parseColor("#151923"), Color.parseColor("#252C3B"), Color.parseColor("#D0D7E3"),
            v -> confirmAndRun(
                "Reboot to Fastboot?",
                "The device will reboot into Fastboot (bootloader) mode.",
                "Reboot Fastboot",
                RootOps::rebootFastboot
            )
        );
        btnFastboot = (View) tFb.getTag();
        root.addView(btnFastboot);

        TextView tReset = makeButton(
            "Reset iOS Data (/private/var)",
            "Wipes only iOS user data on rawdump (300 MiB) so iOS starts fresh on next boot. Android data is never touched.",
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
        footerLog.setText("Tip: Add the 'Boot iOS 16.5' tile to your Android Quick Settings panel for 1-swipe access!");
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
                valRoot.setText(st.hasRoot ? "Granted (uid=0, slot " + st.slot + ")" : "Denied");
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
                valSys.setText(allSys ? "Ready (APFS + XNUP)" : "Not Staged");
                valSys.setTextColor(Color.parseColor(allSys ? "#30D158" : "#FF453A"));

                valVar.setText(st.varState);
                valVar.setTextColor(Color.parseColor(st.varState.startsWith("Active") ? "#30D158" : "#FF9F0A"));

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
            .setNegativeButton("Cancel", null)
            .setPositiveButton(okText, (d, w) -> {
                Toast.makeText(this, "Working...", Toast.LENGTH_SHORT).show();
                bg.execute(() -> {
                    String err = op.run();
                    ui.post(() -> {
                        if (err != null) {
                            new AlertDialog.Builder(this)
                                .setTitle("Failed")
                                .setMessage(err)
                                .setPositiveButton("OK", null)
                                .show();
                        } else {
                            Toast.makeText(this, "Done!", Toast.LENGTH_SHORT).show();
                            refreshStatus();
                        }
                    });
                });
            })
            .show();
    }

    private void confirmDoubleReset() {
        new AlertDialog.Builder(this)
            .setTitle("Reset iOS Data (/private/var)?")
            .setMessage("All notes, Wi-Fi settings, and files inside iOS (rawdump 300 MiB) will be erased. Your Android data remains 100% safe.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Continue", (d, w) -> confirmAndRun(
                "Final Confirmation",
                "Are you sure you want to wipe the iOS data partition (rawdump) now?",
                "Yes, Reset iOS",
                RootOps::resetIosUserData
            ))
            .show();
    }
}
