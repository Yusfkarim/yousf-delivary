# CyberLab

A standalone Android app with a **real Debian Linux environment inside it** (`proot`),
a dark hacker/cyber UI, live sessions, and a strictly **defensive** toolset:
log triage, hash identification, password/policy audit, read-only LAN inventory and a
CVE‑2023‑45866 self-check & remediation guide.

> **Status of this drop.** The project is complete and statically audited (brace/import/XML
> checks pass), but it was authored in an environment **without** the Android SDK, so the
> first `./gradlew assembleDebug` has not been run here. Everything you need to compile it —
> including the proot packaging step — is below, and §6 covers the failure modes.

> **Scope, on purpose.** This is not `DEDSEC_BKIF` and it never will be. There is no
> Bluetooth keystroke-injection code, no exploit, no payload runner and no code that
> touches a device you do not own. Network checks are refused unless the target is a
> private range **and** inside the subnet this phone is attached to.

---

## 1. What you get

| Area | Detail |
| --- | --- |
| UI | Kotlin + Jetpack Compose, 375×812 first, zero horizontal overflow, obsidian `#05070A`, neon cyan/emerald/crimson, glass panels, monospace telemetry, status badges, RTL/LTR safe |
| Linux | Debian rootfs under `filesDir/cyberlab/linux/debian`, launched with `proot --kill-on-exit -0 --link2symlink`, `HOME=/root`, `PATH`, `TMPDIR=/tmp`, `XDG_*` all inside the rootfs and persistent |
| Sessions | live streamed output, stop (SIGTERM → SIGKILL), history, timeout, retry, rate limit |
| Actions | Linux health · install tooling · neighbour cache · LAN port check (own subnet only) · grep a log · hash identify · password audit · log triage |
| Reports | JSON · Markdown · TXT · HTML (print/PDF ready), each with command + timestamps + exit code + provenance |
| Files | pick any document via SAF → copied to `exchange/` → bind-mounted at `/exchange` inside proot |

Screens: **TERM** (runtime + stream + prompt) · **ACTIONS** (presets) · **REPORT** (export/share) · **GUIDE** (CVE‑2023‑45866).

---

## 2. Build it (two commands)

### Prerequisites

* JDK 17 (`sudo apt install openjdk-17-jdk`)
* Android SDK, `ANDROID_HOME` exported, `platforms;android-34` + `build-tools;34.0.0`
  (Android Studio sets this up for you, or use the command line tools)
* Build‑machine helpers for the proot step: `sudo apt install curl binutils xz-utils patchelf`
* Gradle 8.7 (or let the wrapper bootstrap itself, see below)

### Build

```bash
cd cyberlab

# 0) point Gradle at your SDK (Android Studio writes this for you)
echo "sdk.dir=$ANDROID_HOME" > local.properties

# 1) put proot into the APK as a native lib (needed once, and after ABI changes)
./tools/fetch-proot.sh arm64-v8a

# 2) compile
gradle wrapper --gradle-version 8.7    # only if ./gradlew does not exist yet
./gradlew assembleDebug
```

or just:

```bash
./tools/build-apk.sh
```

**Exact output path**

```
cyberlab/app/build/outputs/apk/debug/app-debug.apk
```

Release variant (unsigned unless you add a keystore):

```bash
./gradlew assembleRelease
# cyberlab/app/build/outputs/apk/release/app-release-unsigned.apk
```

### Install

```bash
adb install -r cyberlab/app/build/outputs/apk/debug/app-debug.apk
# or copy the APK to the phone and open it (allow "install unknown apps")
```

Minimum Android: **8.0 (API 26)**. Target: **API 34**.

---

## 3. First run: bring up Linux

1. Open the app → **TERM** tab → **INITIALISE LINUX**.
2. Paste a Debian/Ubuntu **rootfs tarball URL** (`.tar.xz` or `.tar.gz`).
   Good sources:
   * `termux/proot-distro` **release assets**, e.g. `debian-bookworm-aarch64-pd-v4.x.x.tar.xz`
     → `https://github.com/termux/proot-distro/releases`
   * your own image: `docker export <container> | gzip > rootfs.tar.gz`
3. Tap **INSTALL**. It downloads to app-private storage, unpacks in-process
   (`TarExtractor`, no external `tar`), copies `/opt/cyberlab` helpers and writes the
   phone's live DNS resolvers into `/etc/resolv.conf`.
4. **ACTIONS → Install tooling** runs `apt-get install nmap iproute2 procps python3`.

Everything lives in:

```
/data/data/com.cyberlab.app/files/cyberlab/linux/
├── debian/      # rootfs — HOME=/root persists across restarts
├── exchange/    # bind-mounted at /exchange inside the container
└── downloads/   # rootfs archive cache (deleted after unpack)
```

---

## 4. Architecture

```
app/src/main/java/com/cyberlab/app/
├── CyberLabApp.kt          Application → AppGraph
├── MainActivity.kt         single activity, Compose content
├── core/
│   ├── AppGraph.kt         tiny service locator
│   ├── Storage.kt          every path the app owns, under filesDir/cyberlab
│   ├── LinuxRuntime.kt     bootstrap, env, proot argv, process launch
│   ├── TarExtractor.kt     ustar + GNU long names + pax, gzip/xz, path-traversal safe
│   ├── ShellProcess.kt     /system/bin/sh wrapper with a real pid + SIGTERM/SIGKILL
│   ├── SessionManager.kt   streaming, timeout, retry, rate limit, history
│   ├── Actions.kt          the defensive catalogue
│   ├── ActionRunner.kt     validation → execution (single choke point)
│   ├── Validate.kt         RFC1918 + own-subnet + allow-list + metacharacter checks
│   ├── HashTools.kt        offline hash format identification
│   ├── PasswordAudit.kt    entropy + pattern audit, never echoes the secret
│   ├── LogTriage.kt        local log analysis
│   ├── ReportExporter.kt   JSON / Markdown / TXT / HTML + FileProvider share
│   └── FileBridge.kt       SAF document → exchange/
└── ui/                     Theme, Components, RootScaffold, Terminal, Actions, Reports, Guide
```

**Process lifecycle.** proot is started as
`sh -c 'echo CYBERLAB_PID:$$; exec …'`, so the app knows the real pid before `exec`
replaces the shell. `STOP` sends SIGTERM to the pid, its process group and its
children, then SIGKILL after 2.5 s if the process is still alive. proot is also
started with `--kill-on-exit`, so traced children die with it — no zombies, no
orphaned sessions, no leaked file descriptors.

**Environment inside the container**

| var | value |
| --- | --- |
| `HOME` | `/root` (persists in the rootfs) |
| `PATH` | `/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin` |
| `TMPDIR` / `TMP` / `TEMP` | `/tmp` |
| `XDG_CONFIG_HOME` | `/root/.config` |
| `XDG_DATA_HOME` | `/root/.local/share` |
| `XDG_CACHE_HOME` | `/root/.cache` |
| `LANG` / `LC_ALL` | `C.UTF-8` |

---

## 5. Safety model

* **Own network only.** A subnet is rejected unless it is RFC1918 *and* fully inside
  the subnet read from `NetworkInterface` on this device; `/8`‑style sweeps are
  refused (max `/22`).
* **No shell injection.** Every argument must match `[A-Za-z0-9._:/@%+=,-]`, and the
  custom prompt runs only allow‑listed binaries (`nmap`, `ip`, `ss`, `grep`, `df`, …).
  No `bash`/`sh`/`python3` escape hatch.
* **Nothing leaves the device.** Hash/password/log analysis is pure Kotlin; the only
  network traffic is the rootfs download you start yourself (and `apt` when you tap
  *Install tooling*).
* **Reports are local files** in `filesDir/cyberlab/reports`, shared only through the
  Android chooser.

---

## 6. Troubleshooting

| Symptom | Fix |
| --- | --- |
| `libproot.so missing from the APK` | run `./tools/fetch-proot.sh` then rebuild |
| `proot: Permission denied` | you are on a build that copied proot into data storage; it must stay in `jniLibs` |
| `proot: error while loading shared libraries: libtalloc.so.2` | re-run the fetch script — it `patchelf`s `DT_NEEDED` to `libtalloc.so` |
| `apt-get: Temporary failure resolving …` | the rootfs has no DNS: reinstall through the app (it writes `resolv.conf`), or `echo 'nameserver 1.1.1.1' > /etc/resolv.conf` inside the shell |
| Bootstrap fails at 100 % | the tarball probably is not a plain rootfs; export with `docker export` or use a proot-distro asset |
| `nmap` not found | **ACTIONS → Install tooling** |
| App builds but no APK | check `ANDROID_HOME`, `platforms;android-34`, JDK 17 |

---

## 7. Verification checklist (what to look at on the phone)

1. **Boot**: TERM tab shows `NO ROOTFS` → INITIALISE → progress bar → `LINUX READY`.
2. **Persist**: run `date > /root/hello.txt`, kill the app, reopen, `cat /root/hello.txt`.
3. **Env**: run `env | grep -E '^(HOME|TMPDIR|XDG)'` in the prompt.
4. **Live stream + stop**: start *Linux health*, watch lines appear, press STOP mid‑run.
5. **Timeout/retry**: set a short timeout in code or run a slow action; the session ends
   with `TIMEOUT` and no process survives (`ps -ef | grep proot` in another session).
6. **Validation**: *LAN port check* with `8.8.8.0/24` is refused; your own `192.168.x.0/24` runs.
7. **Reports**: export JSON/MD/TXT/HTML from REPORT, open the HTML, print to PDF.
8. **Guide**: GUIDE shows your patch level and opens Bluetooth settings.

---

## 8. Licence

MIT for this project's own code. `proot` and the Debian rootfs keep their own licences
(proot: GPL‑2.0, Debian: DFSG). You are responsible for what you run inside your own
container — keep it inside your own devices and networks.
