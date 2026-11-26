package com.hakios.switcher;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class RootOps {
    public static final String DIR = "/data/adb/hakios";
    public static final String DUAL_IMG = DIR + "/garnet-dualboot.img";
    public static final String ORIG_IMG = DIR + "/recovery_a_orig.img";
    public static final String DEV_RECOVERY = "/dev/block/sde27";
    public static final String DEV_CUST = "/dev/block/sda32";
    public static final String DEV_OPCUST = "/dev/block/sda29";
    public static final String DEV_RAWDUMP = "/dev/block/sda23";

    public static final class CmdResult {
        public final int code;
        public final String stdout;
        public final String stderr;

        public CmdResult(int code, String stdout, String stderr) {
            this.code = code;
            this.stdout = stdout;
            this.stderr = stderr;
        }
    }

    public static final class Status {
        public boolean hasRoot;
        public String slot = "?";
        public String recoveryMode = "Unknown";
        public boolean dualImgPresent;
        public boolean backupPresent;
        public boolean systemReady;
        public boolean payloadReady;
        public String varState = "Unknown";
        public String detail = "";
    }

    public static CmdResult runSu(String script) {
        try {
            Process p = new ProcessBuilder("su").start();
            OutputStream os = p.getOutputStream();
            os.write((script + "\nexit\n").getBytes("UTF-8"));
            os.flush();
            os.close();

            StringBuilder out = new StringBuilder();
            StringBuilder err = new StringBuilder();
            BufferedReader ro = new BufferedReader(new InputStreamReader(p.getInputStream()));
            BufferedReader re = new BufferedReader(new InputStreamReader(p.getErrorStream()));
            String line;
            while ((line = ro.readLine()) != null) {
                out.append(line).append('\n');
            }
            while ((line = re.readLine()) != null) {
                err.append(line).append('\n');
            }
            int code = p.waitFor();
            return new CmdResult(code, out.toString().trim(), err.toString().trim());
        } catch (Exception e) {
            return new CmdResult(-1, "", e.toString());
        }
    }

    public static Status probeStatus() {
        Status s = new Status();
        String script = ""
            + "echo UID=$(id -u)\n"
            + "echo SLOT=$(getprop ro.boot.slot_suffix)\n"
            + "echo DUAL_EXISTS=$([ -f " + DUAL_IMG + " ] && echo 1 || echo 0)\n"
            + "echo BAK_SIZE=$([ -f " + ORIG_IMG + " ] && stat -c %s " + ORIG_IMG + " || echo 0)\n"
            + "echo REC_SHA=$(dd if=" + DEV_RECOVERY + " bs=4096 count=1 2>/dev/null | sha256sum | awk '{print $1}')\n"
            + "echo DUAL_SHA=$([ -f " + DUAL_IMG + " ] && dd if=" + DUAL_IMG + " bs=4096 count=1 2>/dev/null | sha256sum | awk '{print $1}' || echo none)\n"
            + "echo BAK_SHA=$([ -f " + ORIG_IMG + " ] && dd if=" + ORIG_IMG + " bs=4096 count=1 2>/dev/null | sha256sum | awk '{print $1}' || echo none)\n"
            + "echo CUST_MAGIC=$(dd if=" + DEV_CUST + " bs=1 skip=32 count=4 2>/dev/null | od -An -tx1 | tr -d ' \\n')\n"
            + "echo PAY_MAGIC=$(dd if=" + DEV_OPCUST + " bs=4096 skip=86016 count=1 2>/dev/null | head -c 4 | od -An -tx1 | tr -d ' \\n')\n"
            + "echo VAR_SIG=$(dd if=" + DEV_RAWDUMP + " bs=1 skip=1024 count=2 2>/dev/null | od -An -tx1 | tr -d ' \\n')\n";

        CmdResult r = runSu(script);
        if (r.code != 0) {
            s.hasRoot = false;
            s.detail = r.stderr.isEmpty() ? "Root access (MagiskSU / KernelSU) was denied or is unavailable." : r.stderr;
            return s;
        }
        String recSha = "", dualSha = "", bakSha = "", custM = "", payM = "", varSig = "";
        for (String line : r.stdout.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            if ("UID".equals(k)) s.hasRoot = "0".equals(v);
            else if ("SLOT".equals(k)) s.slot = v;
            else if ("DUAL_EXISTS".equals(k)) s.dualImgPresent = "1".equals(v);
            else if ("BAK_SIZE".equals(k)) s.backupPresent = "104857600".equals(v);
            else if ("REC_SHA".equals(k)) recSha = v;
            else if ("DUAL_SHA".equals(k)) dualSha = v;
            else if ("BAK_SHA".equals(k)) bakSha = v;
            else if ("CUST_MAGIC".equals(k)) custM = v;
            else if ("PAY_MAGIC".equals(k)) payM = v;
            else if ("VAR_SIG".equals(k)) varSig = v;
        }
        if (!recSha.isEmpty() && recSha.equals(dualSha)) {
            s.recoveryMode = "HakiOS Dual-Boot Active";
        } else if (!recSha.isEmpty() && recSha.equals(bakSha)) {
            s.recoveryMode = "Original Recovery";
        } else {
            s.recoveryMode = "Custom / Other";
        }
        s.systemReady = "4e585342".equalsIgnoreCase(custM); // "NXSB"
        s.payloadReady = "584e5550".equalsIgnoreCase(payM); // "XNUP"
        if ("4858".equalsIgnoreCase(varSig)) {
            s.varState = "Active (HFSX Journaled 300 MiB)";
        } else if ("482b".equalsIgnoreCase(varSig)) {
            s.varState = "Active (HFS+ 300 MiB)";
        } else {
            s.varState = "Unformatted (auto-formats on Boot #1)";
        }
        return s;
    }

    public static String syncLiveClockToOpcust(Context ctx) {
        try {
            long epochSec = System.currentTimeMillis() / 1000L;
            byte[] blk = new byte[4096];
            ByteBuffer bb = ByteBuffer.wrap(blk).order(ByteOrder.LITTLE_ENDIAN);
            bb.putInt(0x4D544B48); // "HKTM"
            bb.putInt(1);          // version 1
            bb.putLong(epochSec);
            File f = new File(ctx.getCacheDir(), "hktm.bin");
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(blk);
            fos.close();

            String script = ""
                + "set -e\n"
                + "grep -q '^PARTNAME=opcust$' /sys/class/block/sda29/uevent\n"
                + "[ \"$(blockdev --getsize64 " + DEV_OPCUST + ")\" = \"419430400\" ]\n"
                + "dd if=" + f.getAbsolutePath() + " of=" + DEV_OPCUST + " bs=4096 seek=102399 count=1 conv=notrunc status=none\n"
                + "sync\n";
            CmdResult r = runSu(script);
            if (r.code != 0) {
                return "Failed to sync live clock to opcust: " + r.stderr;
            }
            return null;
        } catch (Exception e) {
            return "Clock sync error: " + e.getMessage();
        }
    }

    public static String enableDualBootTrigger() {
        String script = ""
            + "set -e\n"
            + "[ -f " + DUAL_IMG + " ]\n"
            + "[ \"$(stat -c %s " + ORIG_IMG + ")\" = \"104857600\" ]\n"
            + "grep -q '^PARTNAME=recovery_a$' /sys/class/block/sde27/uevent\n"
            + "[ \"$(blockdev --getsize64 " + DEV_RECOVERY + ")\" = \"104857600\" ]\n"
            + "dd if=" + DUAL_IMG + " of=" + DEV_RECOVERY + " bs=4096 conv=notrunc status=none\n"
            + "sync\n";
        CmdResult r = runSu(script);
        return r.code == 0 ? null : ("Failed to flash HakiOS Dual-Boot to recovery_a: " + r.stderr);
    }

    public static String restoreOriginalRecovery() {
        String script = ""
            + "set -e\n"
            + "[ \"$(stat -c %s " + ORIG_IMG + ")\" = \"104857600\" ]\n"
            + "grep -q '^PARTNAME=recovery_a$' /sys/class/block/sde27/uevent\n"
            + "[ \"$(blockdev --getsize64 " + DEV_RECOVERY + ")\" = \"104857600\" ]\n"
            + "dd if=" + ORIG_IMG + " of=" + DEV_RECOVERY + " bs=1048576 status=none\n"
            + "sync\n";
        CmdResult r = runSu(script);
        return r.code == 0 ? null : ("Failed to restore original recovery: " + r.stderr);
    }

    public static String resetIosUserData() {
        String script = ""
            + "set -e\n"
            + "grep -q '^PARTNAME=rawdump$' /sys/class/block/sda23/uevent\n"
            + "[ \"$(blockdev --getsize64 " + DEV_RAWDUMP + ")\" = \"314572800\" ]\n"
            + "dd if=/dev/zero of=" + DEV_RAWDUMP + " bs=1048576 count=1 conv=notrunc status=none\n"
            + "sync\n";
        CmdResult r = runSu(script);
        return r.code == 0 ? null : ("Failed to reset rawdump: " + r.stderr);
    }

    public static String bootToIos(Context ctx) {
        Status st = probeStatus();
        if (!st.hasRoot) return "Root access (MagiskSU / KernelSU) is unavailable.";
        if (!st.systemReady || !st.payloadReady) {
            return "iOS system or payload in cust/opcust is not staged yet.";
        }
        if (!"HakiOS Dual-Boot Active".equals(st.recoveryMode)) {
            String err = enableDualBootTrigger();
            if (err != null) return err;
        }
        String clkErr = syncLiveClockToOpcust(ctx);
        if (clkErr != null) return clkErr;
        CmdResult r = runSu("sync && reboot recovery");
        return r.code == 0 ? null : ("Failed to reboot into recovery: " + r.stderr);
    }

    public static String rebootFastboot() {
        CmdResult r = runSu("sync && reboot bootloader");
        return r.code == 0 ? null : ("Failed to reboot into Fastboot: " + r.stderr);
    }
}
