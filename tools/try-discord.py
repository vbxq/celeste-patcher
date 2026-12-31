#!/usr/bin/env python3
"""Tries a version of Discord under Celeste on an emulator of its own, and writes on one page what broke.

  tools/try-discord.py                  the newest stable version
  tools/try-discord.py 359024           that one
  tools/try-discord.py 359024 --still   only what the files say, no emulator (a minute)

It uses release/ (what ./build.sh gathers, signed by signed/release.py), or the newest release of Celeste with --published. The page is WORK/page.md, its pictures beside it.
To change the version people get: DiscordVersion.BASE in CelesteManager/.../utils/VersionUtils.kt, one line, once the page is good.

To go past the first page it needs an account made for this: --account DIR, a folder with the files email, password and, to try a link and a
notice, channel (the id of a private conversation of that account). Nothing of them is printed.
"""
import argparse, hashlib, json, os, pathlib, re, shlex, shutil, subprocess, sys, time, urllib.request, zipfile
import xml.etree.ElementTree as ET

HERE = pathlib.Path(__file__).resolve().parent
TRACKER = "https://tracker.vendetta.rocks/tracker"
RELEASE = "https://github.com/vbxq/celeste-patcher/releases/latest/download"
SIGNER = "3c39d23cf9367849a5c699395647fe0e5bfea5a1f1f40d8c717ddc70f8bfa113"
APP, MANAGER = "gg.celeste.app", "gg.celeste.manager"
SPLITS = ["base", "config.en", "config.xxhdpi", "config.x86_64", "config.arm64_v8a"]
SECOND_CLIENT = ["libapp.so", "liblibdiscord_wasm_host.so"]
BROKEN = re.compile(r"Cannot read prop|crash occurred|crash landing|UH OH|keeps stopping|has stopped", re.I)
SDK = pathlib.Path(os.environ.get("ANDROID_HOME", pathlib.Path.home() / "Android/Sdk"))
PORT = int(os.environ.get("TRY_PORT", "5580"))
page = []


def say(line=""):
    page.append(line)
    print(line, flush=True)


def good(what, ok, more=""):
    say(f"- {'good' if ok is True else 'NOT TRIED' if ok is None else '**BROKEN**'}: {what}{': ' + more if more else ''}")
    return ok


def run(*a, **k):
    return subprocess.run([str(x) for x in a], capture_output=True, text=True, errors="replace", **k)


def tool(name):
    return sorted((SDK / "build-tools").glob("*/" + name))[-1]


def fetch(url, to):
    request = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    with urllib.request.urlopen(request, timeout=900) as r, open(to, "wb") as f:
        shutil.copyfileobj(r, f)


# ---- the files

def download(version, work):
    folder = work / "discord"
    folder.mkdir()
    say("\n## The files")
    for split in SPLITS:
        apk = folder / f"{split}.apk"
        fetch(f"{TRACKER}/download/{version}/{split}", apk)
        out = run(tool("apksigner"), "verify", "--print-certs", apk)
        signers = set(re.findall(r"^V[\d.]+ Signer.*certificate SHA-256 digest: (\w+)", out.stdout, re.M)) or set(re.findall(r"^Signer #\d+ certificate SHA-256 digest: (\w+)", out.stdout, re.M))
        code = re.search(r"versionCode='(\d+)'", run(tool("aapt2"), "dump", "badging", apk).stdout)
        ok = out.returncode == 0 and signers == {SIGNER} and code and code[1] == str(version)
        if not good(f"{split}, signed by Discord", ok, f"{apk.stat().st_size:,} bytes, sha256 {hashlib.sha256(apk.read_bytes()).hexdigest()}"):
            sys.exit("not Discord's file: stopped")
    return folder


def classes(folder, work):
    """what the hooks look for, by shape, in the dex files; the same rules as CelesteXposed"""
    dex = work / "dex"
    dex.mkdir()
    with zipfile.ZipFile(folder / "base.apk") as z:
        for name in z.namelist():
            if re.fullmatch(r"classes\d*\.dex", name):
                z.extract(name, dex)
    found = {}
    for f in sorted(dex.glob("*.dex")):
        owner = method = None
        for line in subprocess.Popen([tool("dexdump"), f], stdout=subprocess.PIPE, text=True, errors="replace").stdout:
            if "Class descriptor" in line:
                owner = line.split("'")[1]
                found[owner] = set()
            elif line.startswith("      name  "):
                method = line.split("'")[1]
            elif line.startswith("      type  ") and "(" in line:
                found[owner].add((method, line.split("'")[1]))
    return found


def still(version, folder, work):
    say("\n## What the files say")
    with zipfile.ZipFile(folder / "base.apk") as z:
        names = {n.rsplit(".", 1)[0] for n in z.namelist()}
        info = z.getinfo("assets/index.android.bundle")
        with z.open(info) as f:
            head = f.read(12)
    good("the script's engine", head[:8].hex() == "c61fbc03c103191f" and head[8] in (96, 98), f"Hermes {head[8]}; HermesText.kt reads 96 and 98")
    good("the bundle is stored, not compressed", info.compress_type == zipfile.ZIP_STORED)
    with zipfile.ZipFile(folder / "config.xxhdpi.apk") as z:
        big = {n.rsplit(".", 1)[0] for n in z.namelist()}
    pictures = HERE.parent / "CelesteManager/app/src/main/assets/pictures"
    lost = [str(p.relative_to(pictures / part)) for part, there in (("base", names), ("xxhdpi", big)) for p in (pictures / part).rglob("*.*")
            if str(p.relative_to(pictures / part)).rsplit(".", 1)[0] not in there]
    good("our pictures have their place", not lost, ", ".join(lost[:8]) + (f" and {len(lost) - 8} more" if len(lost) > 8 else ""))
    c = classes(folder, work)
    s, l = "Ljava/lang/String;", "Ljava/util/"
    react = c.get("Lcom/facebook/react/runtime/ReactInstance;", set())
    own = "Lcom/facebook/react/runtime/ReactInstance;"
    good("the loader of scripts", all(sum(t == f"({own}{x}{s})V" for _, t in react) == 1 for x in ("Landroid/content/res/AssetManager;", s)))
    urls = [k for k, m in c.items() if any(n == "<init>" and re.fullmatch(rf"\({s * 4}I{l}(Array)?List;{l}(Array)?List;{s}{s}\)V", t) for n, t in m)]
    good("the class of addresses (HttpUrl)", len(urls) == 1, ", ".join(urls))
    for name in ("com/facebook/react/modules/network/NetworkingModule", "com/facebook/react/modules/blob/FileReaderModule", "com/facebook/react/bridge/Arguments", "com/horcrux/svg/RNSVGRenderableManager"):
        good(name.rsplit("/", 1)[1], f"L{name};" in c)
    with zipfile.ZipFile(folder / "config.arm64_v8a.apk") as z:
        libs = {n.rsplit("/", 1)[1]: i.file_size for n, i in ((i.filename, i) for i in z.infolist()) if n.endswith(".so")}
    second = [n for n in SECOND_CLIENT if n in libs]
    good("the second client can be left out", len(second) == len(SECOND_CLIENT) or not any("/phoenix_launch/" in k for k in c), f"{sum(libs[n] for n in second):,} bytes less")
    heavy = sorted((n for n in libs if n not in SECOND_CLIENT), key=libs.get)[-5:]
    say(f"- the heaviest libraries that stay: {', '.join(f'{n} {libs[n]:,}' for n in reversed(heavy))}")


# ---- the emulator

class Phone:
    def __init__(self, work):
        self.work, self.serial = work, f"emulator-{PORT}"
        self.env = os.environ | {"ANDROID_AVD_HOME": str(work / "avd"), "ANDROID_USER_HOME": str(work / "android"), "ANDROID_HOME": str(SDK), "ANDROID_SDK_ROOT": str(SDK)}
        self.process = None

    def adb(self, *a, **k):
        return run(SDK / "platform-tools/adb", "-s", self.serial, *a, **k)

    def sh(self, command):
        return self.adb("shell", command).stdout.replace("\r", "")

    def start(self):
        free = int(re.search(r"MemAvailable:\s+(\d+)", open("/proc/meminfo").read())[1]) // 1024
        if free < 5500:
            sys.exit(f"{free} MB of memory are free, the emulator wants 5500")
        if re.search(r"^emulator-\d+", run(SDK / "platform-tools/adb", "devices").stdout, re.M):
            sys.exit("an emulator runs already: one at a time")
        avd = self.work / "avd/try.avd"
        avd.mkdir(parents=True)
        (self.work / "android").mkdir()
        (self.work / "avd/try.ini").write_text(f"avd.ini.encoding=UTF-8\npath={avd}\ntarget=android-34\n")
        (avd / "config.ini").write_text("\n".join([
            "AvdId=try", "avd.ini.encoding=UTF-8", "PlayStore.enabled=false", "abi.type=x86_64", "hw.cpu.arch=x86_64", "hw.cpu.ncore=4", "hw.ramSize=3072M",
            "vm.heapSize=256M", "hw.lcd.width=1080", "hw.lcd.height=2400", "hw.lcd.density=420", "hw.keyboard=yes", "hw.gpu.enabled=yes",
            "hw.gpu.mode=swiftshader_indirect", "disk.dataPartition.size=8G", "image.sysdir.1=system-images/android-34/google_apis/x86_64/",
            "tag.id=google_apis", "target=android-34", "fastboot.forceColdBoot=yes", ""]))
        self.process = subprocess.Popen(["nice", "-n", "15", str(SDK / "emulator/emulator"), "-avd", "try", "-no-window", "-no-audio", "-gpu", "swiftshader_indirect",
                                         "-no-snapshot", "-no-boot-anim", "-port", str(PORT), "-cores", "4"], env=self.env, stdout=open(self.work / "emulator.log", "w"), stderr=subprocess.STDOUT)
        for _ in range(120):
            if self.sh("getprop sys.boot_completed").strip() == "1":
                break
            time.sleep(3)
        else:
            sys.exit("the emulator did not start: emulator.log")
        self.adb("root")
        time.sleep(4)
        self.adb("wait-for-device")

    def stop(self):
        if self.process:
            self.adb("emu", "kill")
            try:
                self.process.wait(40)
            except subprocess.TimeoutExpired:
                self.process.terminate()

    def screen(self, system=False):
        """the words shown, where, and whether one types there; with the shade of android's own when told"""
        for _ in range(4):
            self.sh("uiautomator dump /sdcard/u.xml >/dev/null 2>&1")
            x = self.adb("exec-out", "cat /sdcard/u.xml; rm -f /sdcard/u.xml").stdout
            if x.startswith("<?xml"):
                out = []
                for n in ET.fromstring(x).iter("node"):
                    words, b = n.get("text") or n.get("content-desc") or "", list(map(int, re.findall(r"\d+", n.get("bounds"))))
                    if (words or n.get("class").endswith("EditText")) and b[2] > b[0] and b[3] > b[1] and (system or n.get("package") != "com.android.systemui"):
                        out.append((words, ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2), n.get("class").endswith("EditText")))
                return out
            time.sleep(1)
        return []

    def words(self):
        return "\n".join(w for w, _, _ in self.screen())

    def tap(self, at):
        self.sh(f"input tap {at[0]} {at[1]}")
        time.sleep(1.5)

    def press(self, *any_of, tries=3, system=False):
        for _ in range(tries):
            seen = self.screen(system)
            for w in any_of:
                hit = [at for t, at, _ in seen if t.strip().lower() == w.lower()] or [at for t, at, _ in seen if w.lower() in t.lower()]
                if hit:
                    self.tap(hit[0])
                    return w
            time.sleep(1.5)

    def shot(self, name):
        with open(self.work / f"{name}.png", "wb") as f:
            subprocess.run([SDK / "platform-tools/adb", "-s", self.serial, "exec-out", "screencap", "-p"], stdout=f)

    def launch(self, package=APP):
        self.sh(f"monkey -p {package} -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1")

    def give(self, file, to, owner):
        self.adb("push", "-q", file, to)
        self.sh(f"chown {owner}:ext_data_rw {to}")


def lay(phone, files, name, folder, owner):
    """the signed list of these files, where the application keeps the one it believes; one that is newer than the published one stays"""
    words = phone.work / "signed"
    words.write_text((files / "celeste.json.sig").read_text().strip() + "\n" + (files / "celeste.json").read_text())
    phone.adb("push", "-q", words, "/data/local/tmp/signed")
    phone.sh(f"mkdir -p {folder}; cp /data/local/tmp/signed {folder}/{name}; chown -R {owner}:{owner} {folder}; restorecon -R {folder}")


def install(phone, version, discord, files):
    say("\n## The installation")
    out = phone.adb("install", files / "CelesteManager.apk")
    if not good("the installer goes on the phone", "Success" in out.stdout, (out.stdout + out.stderr).strip()[-120:]):
        return False
    for permission in ("MANAGE_EXTERNAL_STORAGE", "REQUEST_INSTALL_PACKAGES"):
        phone.sh(f"appops set {MANAGER} {permission} allow")
    phone.sh(f"pm grant {MANAGER} android.permission.POST_NOTIFICATIONS")
    phone.launch(MANAGER)
    time.sleep(8)
    phone.sh(f"am force-stop {MANAGER}")
    owner = phone.sh(f"stat -c %U /data/user/0/{MANAGER}").strip()
    cache, prefs = f"/sdcard/Android/data/{MANAGER}/cache", f"/data/user/0/{MANAGER}/shared_prefs/prefs.xml"
    phone.sh(f"mkdir -p {cache}/{version}")
    for split in SPLITS[:4]:
        phone.give(discord / f"{split}.apk", f"{cache}/{version}/{split}-{version}.apk", owner)
    phone.sh(f"chown {owner}:ext_data_rw {cache}/{version}; [ -f {prefs} ] || echo '<map></map>' > {prefs}; "
             f"sed -i '/discord_version/d; s#</map>#<string name=\"discord_version\">{version}</string></map>#' {prefs}; chown {owner}:{owner} {prefs}; restorecon {prefs}")
    phone.launch(MANAGER)
    time.sleep(8)
    lay(phone, files, "release.signed", f"/data/user/0/{MANAGER}/files", owner)
    phone.give(files / "CelesteXposed.apk", f"{cache}/xposed.apk", owner)
    phone.adb("logcat", "-c")
    if "Start update" in phone.words():
        phone.sh("input keyevent 4")
        time.sleep(1)
    phone.shot("1_installer")
    if not good("the installer offers it", bool(phone.press("Install", "Update", "Reinstall"))):
        return False
    start = time.time()
    while time.time() - start < 900:
        time.sleep(4)
        focus = phone.sh("dumpsys window | grep mCurrentFocus")
        if "packageinstaller" in focus:
            time.sleep(5)
            phone.press("Install", "Update")
            time.sleep(12)
        elif "not responding" in focus.lower():
            phone.press("Wait")
        if f"package:{APP}\n" in phone.sh("pm list packages"):
            break
    log = phone.adb("logcat", "-d", "-s", "StepRunner:V").stdout
    (phone.work / "installer.log").write_text(log)
    phone.shot("2_installed")
    lost = sorted(set(re.findall(r"(?:LOST.*|Failed on.*)", log)))
    done = f"versionCode={version}" in phone.sh(f"dumpsys package {APP}")
    good("Celeste is installed", done, f"{time.time() - start:.0f} s")
    good("every step of the installer found its place", done and not lost, "; ".join(lost))
    return done


def look(phone, name, seconds=25):
    """a cold start; what the app shows and what its log says is broken"""
    phone.sh(f"am force-stop {APP}")
    phone.adb("logcat", "-b", "main,system", "-c")
    phone.launch()
    time.sleep(seconds)
    words = phone.words()
    phone.shot(name)
    log = phone.adb("logcat", "-d").stdout
    (phone.work / f"{name}.log").write_text(log)
    return words, log


def known():
    return {x.strip() for x in (HERE / "known-lost.txt").read_text().splitlines() if x.strip() and x[0] != "#"}


def play(phone, files, account):
    say("\n## The application")
    for p in ("POST_NOTIFICATIONS", "CAMERA", "RECORD_AUDIO"):
        phone.sh(f"pm grant {APP} android.permission.{p}")
    phone.adb("logcat", "-b", "crash", "-c")
    words, log = look(phone, "3_first_start", 40)
    lost = {re.sub(r"^LOST: ", "", x) for x in re.findall(r"LOST: .*", log)}
    good("the first start after the installation", bool(words) and not BROKEN.search(words) and not lost - known(), "; ".join(sorted(lost - known())) or "3_first_start.png")
    # the script of these files, not the published one
    scripts, owner = f"/data/user/0/{APP}/files/pyoncord/script", phone.sh(f"stat -c %U /data/user/0/{APP}").strip()
    phone.adb("push", "-q", files / "celeste.js", "/data/local/tmp/celeste.js")
    phone.sh(f"mkdir -p {scripts}; cp /data/local/tmp/celeste.js {scripts}/{hashlib.sha256((files / 'celeste.js').read_bytes()).hexdigest()[:16]}-celeste.js")
    lay(phone, files, "celeste.js.signed", scripts, owner)
    words, log = look(phone, "4_second_start", 40)
    good("it starts", bool(words) and not BROKEN.search(words) and bool(phone.sh(f"pidof {APP}").strip()), words.replace("\n", " | ")[:200] if BROKEN.search(words) else "")
    good("our script runs", "Loading script: " + scripts in log)
    good("it asks Celeste", "-> https://celeste.gg/" in log, f"{log.count('Redirect: ')} addresses changed")
    lost = {re.sub(r"^LOST: ", "", x) for x in re.findall(r"LOST: .*", log)}
    good("every hook of the module found its place", not lost - known(), "; ".join(sorted(lost - known())))
    if not account:
        good("signed in", None, "no --account")
    else:
        signed = sign_in(phone, account)
        if signed and (account / "channel").exists():
            conversation(phone, (account / "channel").read_text().strip())
    crash = phone.adb("logcat", "-d", "-b", "crash").stdout
    good("nothing crashed", APP not in crash, "crash.log" if APP in crash else "")
    (phone.work / "crash.log").write_text(crash)
    asked = set(re.findall(r"PlayAssetDelivery: (?:Starting|Skipping) fetch for ([\w-]+)", "".join(p.read_text() for p in phone.work.glob("[3-9]_*.log")) + phone.adb("logcat", "-d").stdout))
    good("nothing is left to Google's shop, which only serves its own installations", not asked - known(), "asked of it: " + ", ".join(sorted(asked - known())) if asked - known() else "")
    caches = phone.adb("exec-out", f"cat /data/user/0/{APP}/files/pyoncord/caches/metro_modules.json").stdout
    try:
        lookups = json.loads(caches)["findIndex"]
    except (ValueError, KeyError):
        good("what our script looks for in the app", False, "the list of what it found cannot be read")
        return
    missing = {k for k, v in lookups.items() if v is not None and not any(x[0] != "_" for x in v)}
    good(f"what our script looks for in the app ({len(lookups)} things)", not missing - known(), "; ".join(sorted(missing - known())))
    back = sorted(x for x in known() if x in lookups and x not in missing)
    if back:
        say(f"- found again, take it out of known-lost.txt: {'; '.join(back)}")


def sign_in(phone, account):
    phone.press("Log In", "Se connecter")
    time.sleep(3)
    fields = [at for _, at, field in phone.screen() if field]
    if len(fields) < 2:
        phone.shot("5_signed_in")
        return good("signed in", False, "the page has no two fields")
    for at, name in zip(fields, ("email", "password")):
        phone.tap(at)
        phone.sh(f"input text {shlex.quote((account / name).read_text().strip())}")
        time.sleep(1)
    phone.sh("input keyevent 111")
    time.sleep(1)
    phone.press("Log In", "Se connecter")
    time.sleep(18)
    words, _ = look(phone, "5_signed_in", 20)
    return good("signed in, and still so after a cold start", bool(re.search(r"Direct Messages|Messages priv", words)))


def conversation(phone, channel):
    def opens(name, tries=10):
        for _ in range(tries):
            time.sleep(3)
            seen = phone.screen()
            words = "\n".join(w for w, _, _ in seen)
            if BROKEN.search(words):
                break
            if any(field for _, _, field in seen) and re.search(r"\d:\d\d", words):
                phone.shot(name)
                return True
        phone.shot(name)
        return False

    phone.sh(f"am force-stop {APP}")
    phone.sh(f"am start -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d https://celeste.gg/channels/@me/{channel} {APP}")
    good("a link opens its conversation, the app closed", opens("6_link"))
    phone.sh("input keyevent 3")
    time.sleep(6)
    phone.sh(f"am kill {APP}")
    time.sleep(2)
    now = int(time.time() * 1000)
    message, words = (now - 1420070400000) << 22, f"try{now % 100000}"
    fields = {"google.message_id": message, "type": "MESSAGE_CREATE", "notif_type_id": 1, "sent_at_ms": now, "notif_instance_id": message, "message_id": message, "message_type_": 0,
              "message_content": words, "channel_id": channel, "channel_type": 1, "channel_name": "try", "user_id": 1, "user_username": "try", "user_global_name": "Try"}
    phone.sh(f"am broadcast -a com.google.android.c2dm.intent.RECEIVE -n {APP}/com.google.firebase.iid.FirebaseInstanceIdReceiver -f 0x10000020 "
             + " ".join(f"--es {k} {shlex.quote(str(v))}" for k, v in fields.items()))
    for _ in range(20):
        time.sleep(2)
        if words in phone.sh("dumpsys notification --noredact"):
            break
    else:
        good("a notice shows, the app closed", False)
        return
    good("a notice shows, the app closed", True)
    phone.sh("cmd statusbar expand-notifications")
    time.sleep(2)
    good("pressed, it opens its conversation", bool(phone.press(words, system=True)) and opens("7_notice"))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("version", nargs="?", default="newest", help="a version code such as 359024")
    ap.add_argument("--still", action="store_true", help="only what the files say")
    ap.add_argument("--published", action="store_true", help="the newest release of Celeste instead of release/")
    ap.add_argument("--account", type=pathlib.Path, help="folder with email, password, channel")
    ap.add_argument("--work", type=pathlib.Path, help="a folder that is not there yet")
    ap.add_argument("--keep", action="store_true", help="leave the emulator's disk")
    args = ap.parse_args()
    index = json.load(urllib.request.urlopen(urllib.request.Request(TRACKER + "/index", headers={"User-Agent": "Mozilla/5.0"}), timeout=30))["latest"]
    version = index["stable"] if args.version == "newest" else int(args.version)
    work = (args.work or pathlib.Path.home() / ".cache/celeste-try" / f"{version}-{time.strftime('%m%d-%H%M')}").resolve()
    work.mkdir(parents=True)
    base = re.search(r"BASE = DiscordVersion\((\d+), (\d+)", (HERE.parent / "CelesteManager/app/src/main/java/gg/celeste/manager/utils/VersionUtils.kt").read_text())
    say(f"# Discord {version} under Celeste, {time.strftime('%d %B %Y, %H:%M')}\n\nPeople get {base[1]}.{base[2]} today. The newest: stable {index['stable']}, beta {index['beta']}, alpha {index['alpha']}.")
    phone = Phone(work)
    try:
        discord = download(version, work)
        still(version, discord, work)
        if not args.still:
            files = HERE.parent / "release"
            if args.published:
                files = work / "celeste"
                files.mkdir()
                for name in ("celeste.json", "celeste.json.sig", "celeste.js", "CelesteManager.apk", "CelesteXposed.apk"):
                    fetch(f"{RELEASE}/{name}", files / name)
            phone.start()
            if install(phone, version, discord, files):
                play(phone, files, args.account)
            say("\nBy hand before it goes to people: voice with DAVE against a browser, camera, a call that rings, a file sent, the shop, the settings.")
    finally:
        phone.stop()
        broken = sum("**BROKEN**" in x for x in page)
        say(f"\n**{broken} broken.** Pictures and logs: {work}")
        (work / "page.md").write_text("\n".join(page) + "\n")
        for name in ("dex",) + (() if args.keep else ("avd", "android")):
            shutil.rmtree(work / name, ignore_errors=True)
    sys.exit(1 if broken else 0)


if __name__ == "__main__":
    main()
