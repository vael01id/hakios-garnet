#!/usr/bin/env python3
"""
HakiOS Garnet Split-Storage Dual-Boot Installer (Experimental / Custom ROMs Only)

Safety invariants:
  - 0% GPT modification
  - 0% userdata modification
  - 0% boot_a modification (requires active slot _a)
  - Aborts immediately if cust, opcust, or rawdump are mounted, listed in vendor fstab,
    or differ by even 1 byte from expected SM7435 Garnet sizes.
  - Mandatory 100 MiB recovery_a backup before touching recovery_a.
"""
import argparse
import hashlib
import os
import shutil
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ADB = os.path.join(ROOT, "tools", "platform-tools", "adb.exe")
if not os.path.exists(ADB):
    ADB = shutil.which("adb") or "adb"

SYSTEM_APFS = os.path.join(ROOT, "userland", "system.apfs")
PAYLOAD_UFS = os.path.join(ROOT, "payloads", "dualboot-ufs-payload.bin")
DUALBOOT_IMG = os.path.join(ROOT, "garnet-dualboot.img")
SWITCHER_APK = os.path.join(ROOT, "HakiOS-Switcher.apk")
BACKUP_DIR = os.path.join(ROOT, "backups")
BACKUP_PC = os.path.join(BACKUP_DIR, "recovery_a_orig.img")
PHONE_DIR = "/data/adb/hakios"
PHONE_TMP = "/data/local/tmp/hakios_stage_chunk.bin"

CUST_BYTES = 2048 * 1024 * 1024        # 2,147,483,648 B (/dev/block/sda32)
OPCUST_BYTES = 400 * 1024 * 1024       # 419,430,400 B (/dev/block/sda29)
OPCUST_PAYLOAD_MB = 336                # 352,321,536 B offset in opcust
RAWDUMP_BYTES = 300 * 1024 * 1024      # 314,572,800 B (/dev/block/sda23)
RECOVERY_BYTES = 100 * 1024 * 1024     # 104,857,600 B (/dev/block/sde27)
CHUNK_BYTES = 256 * 1024 * 1024


def run_adb(args, check=True, capture=True):
    cmd = [ADB] + args
    if capture:
        res = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
        if check and res.returncode != 0:
            raise RuntimeError(f"adb {' '.join(args)} failed ({res.returncode}):\n{res.stdout}\n{res.stderr}")
        return res.stdout.strip()
    res = subprocess.run(cmd)
    if check and res.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)} failed ({res.returncode})")
    return ""


def run_su(script, check=True):
    res = subprocess.run(
        [ADB, "shell", "su"],
        input=script.rstrip() + "\nexit\n",
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        text=True,
    )
    if check and res.returncode != 0:
        raise RuntimeError(f"su script failed ({res.returncode}):\nSTDOUT:\n{res.stdout}\nSTDERR:\n{res.stderr}")
    return res.stdout.strip()


def sha256_file(path, offset=0, length=None):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        f.seek(offset)
        rem = length
        while True:
            want = 4 * 1024 * 1024 if rem is None else min(4 * 1024 * 1024, rem)
            if want <= 0:
                break
            b = f.read(want)
            if not b:
                break
            h.update(b)
            if rem is not None:
                rem -= len(b)
    return h.hexdigest()


def verify_device_and_partitions(allow_nonempty_cust=False):
    print("[1/5] Checking ADB, root (uid=0), active slot, and partition safety...")
    devs = run_adb(["devices"])
    lines = [l.strip() for l in devs.splitlines()[1:] if l.strip()]
    online = [l.split()[0] for l in lines if "\tdevice" in l]
    if len(online) != 1:
        raise RuntimeError(f"Expected 1 online ADB device, found: {lines}")

    if run_su("id -u").strip() != "0":
        raise RuntimeError("Root access (MagiskSU / KernelSU) is required.")

    slot = run_adb(["shell", "getprop", "ro.boot.slot_suffix"]).strip()
    if slot != "_a":
        raise RuntimeError(f"Expected active slot _a, got {slot!r}. Aborting for safety.")

    mounts = run_su("cat /proc/mounts")
    fstab = run_su("cat /vendor/etc/fstab* 2>/dev/null || true")
    checks = [
        ("recovery_a", "/dev/block/sde27", RECOVERY_BYTES, False),
        ("cust", "/dev/block/sda32", CUST_BYTES, True),
        ("opcust", "/dev/block/sda29", OPCUST_BYTES, True),
        ("rawdump", "/dev/block/sda23", RAWDUMP_BYTES, True),
    ]
    for pname, expected_dev, expected_sz, must_be_unused in checks:
        bdev = os.path.basename(expected_dev)
        out = run_su(
            f"readlink -f /dev/block/by-name/{pname}; "
            f"blockdev --getsize64 {expected_dev}; "
            f"grep '^PARTNAME=' /sys/class/block/{bdev}/uevent"
        )
        parts = [x.strip() for x in out.splitlines() if x.strip()]
        if len(parts) < 3 or parts[0] != expected_dev or int(parts[1]) != expected_sz or parts[2] != f"PARTNAME={pname}":
            raise RuntimeError(f"Partition mismatch for {pname}: {parts!r}")
        if must_be_unused:
            if expected_dev in mounts or f"/{pname} " in mounts:
                raise RuntimeError(f"{pname} ({expected_dev}) is currently mounted! Not safe on this ROM.")
            if f"/by-name/{pname}" in fstab or f"/{pname} " in fstab:
                raise RuntimeError(f"{pname} appears in /vendor/etc/fstab*! Stock HyperOS /cust is not supported.")
        print(f"  [OK] {pname:10s} -> {parts[0]} ({expected_sz // (1024*1024):4d} MiB, unmounted)")

    if not allow_nonempty_cust:
        # Check if cust already has HakiOS APFS ("NXSB" @ +32) or is all-zero; refuse unknown non-zero content
        cust_sig = run_su("dd if=/dev/block/sda32 bs=1 skip=32 count=4 2>/dev/null | od -An -tx1 | tr -d ' \\n'")
        cust_head = run_su("dd if=/dev/block/sda32 bs=4096 count=1 2>/dev/null | tr -d '\\0' | wc -c").strip()
        if cust_sig != "4e585342" and cust_head != "0":
            raise RuntimeError(
                "cust (/dev/block/sda32) is non-empty and not an existing HakiOS APFS image! "
                "Your ROM may store data in cust. Pass --force-cust only if you verified cust is unused."
            )


def backup_recovery_a():
    print("[2/5] Backing up original recovery_a (/dev/block/sde27, 100 MiB)...")
    os.makedirs(BACKUP_DIR, exist_ok=True)
    run_su(f"mkdir -p {PHONE_DIR} && chmod 700 {PHONE_DIR}")
    phone_bak = f"{PHONE_DIR}/recovery_a_orig.img"

    if os.path.exists(BACKUP_PC) and os.path.getsize(BACKUP_PC) == RECOVERY_BYTES:
        print(f"  [OK] Existing PC backup verified: {BACKUP_PC}")
    else:
        cur_head = run_su("dd if=/dev/block/sde27 bs=4096 count=1 2>/dev/null | sha256sum").split()[0]
        if os.path.exists(DUALBOOT_IMG) and cur_head == sha256_file(DUALBOOT_IMG, 0, 4096):
            raise RuntimeError("recovery_a already contains garnet-dualboot.img but no backup exists!")
        run_su(f"dd if=/dev/block/sde27 of={phone_bak} bs=1048576 status=none && sync")
        phone_sha = run_su(f"sha256sum {phone_bak}").split()[0]
        run_su(f"cp {phone_bak} /data/local/tmp/rec_bak_pull.img && chmod 644 /data/local/tmp/rec_bak_pull.img")
        run_adb(["pull", "/data/local/tmp/rec_bak_pull.img", BACKUP_PC], capture=False)
        run_su("rm -f /data/local/tmp/rec_bak_pull.img")
        if sha256_file(BACKUP_PC) != phone_sha:
            raise RuntimeError("recovery_a backup SHA-256 mismatch!")
        print(f"  [OK] Backed up to {BACKUP_PC}")

    if run_su(f"[ -f {phone_bak} ] && stat -c %s {phone_bak} || echo 0").strip() != str(RECOVERY_BYTES):
        run_adb(["push", BACKUP_PC, PHONE_TMP], capture=True)
        run_su(f"cp {PHONE_TMP} {phone_bak} && rm -f {PHONE_TMP}")


def stream_region(src_path, src_offset, length, dst_dev, dst_seek_mb, label):
    total_chunks = (length + CHUNK_BYTES - 1) // CHUNK_BYTES
    written = 0
    idx = 0
    with open(src_path, "rb") as f:
        f.seek(src_offset)
        while written < length:
            idx += 1
            take = min(CHUNK_BYTES, length - written)
            data = f.read(take)
            pad = (-len(data)) % 4096
            if pad:
                data += b"\x00" * pad
            csha = hashlib.sha256(data).hexdigest()
            with tempfile.NamedTemporaryFile(delete=False, suffix=".bin") as tf:
                tf.write(data)
                tmp_pc = tf.name
            try:
                lba = (dst_seek_mb * 1024 * 1024 + written) // 4096
                print(f"  [{label}] chunk {idx}/{total_chunks} -> {dst_dev} @ LBA {lba}...")
                run_adb(["push", tmp_pc, PHONE_TMP], capture=True)
                if run_su(f"sha256sum {PHONE_TMP}").split()[0] != csha:
                    raise RuntimeError(f"ADB push corruption on {label} chunk {idx}")
                run_su(f"dd if={PHONE_TMP} of={dst_dev} bs=4096 seek={lba} conv=notrunc status=none && rm -f {PHONE_TMP} && sync")
            finally:
                if os.path.exists(tmp_pc):
                    os.remove(tmp_pc)
            written += take


def stage_images(skip_system=False, format_var=False):
    sys_size = os.path.getsize(SYSTEM_APFS)
    pay_size = os.path.getsize(PAYLOAD_UFS)
    tail_size = sys_size - CUST_BYTES
    assert 0 < tail_size <= OPCUST_PAYLOAD_MB * 1024 * 1024
    assert pay_size < (400 - OPCUST_PAYLOAD_MB) * 1024 * 1024

    if not skip_system:
        print(f"[3/5] Staging system.apfs ({sys_size/(1024*1024):.2f} MiB) into cust + opcust...")
        stream_region(SYSTEM_APFS, 0, CUST_BYTES, "/dev/block/sda32", 0, "cust")
        stream_region(SYSTEM_APFS, CUST_BYTES, tail_size, "/dev/block/sda29", 0, "opcust-sys")
        if run_su("sha256sum /dev/block/sda32").split()[0] != sha256_file(SYSTEM_APFS, 0, CUST_BYTES):
            raise RuntimeError("cust SHA-256 verification failed!")
        if run_su(f"dd if=/dev/block/sda29 bs=4096 count={tail_size // 4096} 2>/dev/null | sha256sum").split()[0] != sha256_file(SYSTEM_APFS, CUST_BYTES, tail_size):
            raise RuntimeError("opcust system tail SHA-256 verification failed!")
        print("  [OK] system.apfs verified on UFS.")

    print(f"[4/5] Staging dualboot-ufs-payload.bin ({pay_size/(1024*1024):.2f} MiB) into opcust+336MiB...")
    stream_region(PAYLOAD_UFS, 0, pay_size, "/dev/block/sda29", OPCUST_PAYLOAD_MB, "opcust-payload")
    raw_pay = open(PAYLOAD_UFS, "rb").read()
    raw_pay += b"\x00" * ((-len(raw_pay)) % 4096)
    if run_su(f"dd if=/dev/block/sda29 bs=4096 skip={OPCUST_PAYLOAD_MB * 256} count={len(raw_pay)//4096} 2>/dev/null | sha256sum").split()[0] != hashlib.sha256(raw_pay).hexdigest():
        raise RuntimeError("opcust payload SHA-256 verification failed!")
    print("  [OK] Payload verified on UFS.")

    print("[5/5] Checking rawdump (/dev/block/sda23, 300 MiB) for persistent /private/var...")
    if format_var:
        run_su("dd if=/dev/zero of=/dev/block/sda23 bs=1048576 count=1 conv=notrunc status=none && sync")
        print("  Cleared rawdump header; iOS will auto-format Case-Sensitive Journaled HFS+ on next boot.")


def enable_trigger():
    if not os.path.exists(BACKUP_PC) or os.path.getsize(BACKUP_PC) != RECOVERY_BYTES:
        raise RuntimeError(f"Missing 100 MiB backup at {BACKUP_PC}!")
    dual_sz = os.path.getsize(DUALBOOT_IMG)
    run_adb(["push", DUALBOOT_IMG, PHONE_TMP], capture=True)
    run_su(f"cp {PHONE_TMP} {PHONE_DIR}/garnet-dualboot.img && rm -f {PHONE_TMP}")
    run_su(f"dd if={PHONE_DIR}/garnet-dualboot.img of=/dev/block/sde27 bs=4096 conv=notrunc status=none && sync")
    got = run_su(f"dd if=/dev/block/sde27 bs=4096 count={(dual_sz + 4095)//4096} 2>/dev/null | head -c {dual_sz} | sha256sum").split()[0]
    if got != sha256_file(DUALBOOT_IMG):
        raise RuntimeError("recovery_a verification failed!")
    print("  [OK] garnet-dualboot.img flashed & verified on recovery_a.")
    if os.path.exists(SWITCHER_APK):
        run_adb(["install", "-r", SWITCHER_APK], capture=False)
        print("  [OK] HakiOS-Switcher.apk installed.")


def main():
    ap = argparse.ArgumentParser(description="HakiOS Garnet Split-Storage Dual-Boot Installer")
    ap.add_argument("--stage", action="store_true", help="Backup recovery_a and stage system.apfs + payload to cust/opcust")
    ap.add_argument("--payload-only", action="store_true", help="Update only dualboot-ufs-payload.bin in opcust+336MiB")
    ap.add_argument("--format-var", action="store_true", help="Clear rawdump header to force fresh HFS+ format")
    ap.add_argument("--enable-trigger", action="store_true", help="Flash garnet-dualboot.img to recovery_a and install HakiOS-Switcher.apk")
    ap.add_argument("--force-cust", action="store_true", help="Allow overwriting non-zero cust if you verified it is unused")
    args = ap.parse_args()

    if not (args.stage or args.payload_only or args.enable_trigger):
        ap.print_help()
        sys.exit(1)

    verify_device_and_partitions(allow_nonempty_cust=args.force_cust)
    if args.stage or args.payload_only:
        backup_recovery_a()
        stage_images(skip_system=args.payload_only, format_var=args.format_var)
    if args.enable_trigger:
        enable_trigger()


if __name__ == "__main__":
    main()
