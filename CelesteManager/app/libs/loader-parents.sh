#!/bin/bash
# Puts xposed.dummy.XResourcesSuperClass and XTypedArraySuperClass in LSPatch's loader.dex.
# LSPatch makes these two while it starts. On the first start of an app Android verifies the loader's classes
# on another thread before that: without its parent XResources is marked broken and the app dies.
# And its copies of the app and of the module are only kept when they are whole: a telephone that goes off
# in the seconds after an installation leaves empty ones, and the app never started again.
# usage: loader-parents.sh lspatch.aar   (ANDROID_HOME set; run once by convert-lspatch.sh)
set -euo pipefail
AAR=$(realpath "$1")
WORK=$(mktemp -d "${TMPDIR:-/tmp}/loader-parents.XXXXXX")
trap 'find "$WORK" -delete' EXIT
D8=$(ls -d "$ANDROID_HOME"/build-tools/*/d8 | sort -V | tail -1)
DEXDUMP=$(dirname "$D8")/dexdump
cd "$WORK"
unzip -q "$AAR" classes.jar
unzip -q classes.jar assets/lspatch/loader.dex
if "$DEXDUMP" assets/lspatch/loader.dex | grep "Class descriptor.*XResourcesSuperClass" >/dev/null; then
  echo "already there"
  exit 0
fi

mkdir -p src/android/content/res src/xposed/dummy out merged
# only to compile: the constructors that the sdk does not show
cat >src/android/content/res/Resources.java <<EOF
package android.content.res;
public class Resources { public Resources(ClassLoader loader) {} }
EOF
cat >src/android/content/res/TypedArray.java <<EOF
package android.content.res;
public class TypedArray { protected TypedArray(Resources resources) {} }
EOF
cat >src/xposed/dummy/XResourcesSuperClass.java <<EOF
package xposed.dummy;
public class XResourcesSuperClass extends android.content.res.Resources {
    public XResourcesSuperClass(ClassLoader loader) { super(loader); }
}
EOF
cat >src/xposed/dummy/XTypedArraySuperClass.java <<EOF
package xposed.dummy;
public class XTypedArraySuperClass extends android.content.res.TypedArray {
    protected XTypedArraySuperClass(android.content.res.Resources resources) { super(resources); }
}
EOF
# exists(path) of LSPatch for its two copies: a file that is no whole zip is not there, it is copied again
cat >src/xposed/dummy/Kept.java <<EOF
package xposed.dummy;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.zip.ZipFile;
public class Kept {
    public static boolean whole(Path path, LinkOption[] options) {
        if (!Files.exists(path, options)) return false;
        try (ZipFile zip = new ZipFile(path.toFile())) {
            return zip.size() > 0;
        } catch (IOException e) {
            android.util.Log.w("LSPatch", "Not whole, copied again: " + path);
            return false;
        }
    }
}
EOF
mkdir -p src/android/util
cat >src/android/util/Log.java <<EOF
package android.util;
public class Log { public static int w(String tag, String message) { return 0; } }
EOF
javac --release 8 -Xlint:-options -d out $(find src -name '*.java')
"$D8" --release --min-api 28 --output merged assets/lspatch/loader.dex out/xposed/dummy/*.class
[ "$(ls merged)" = classes.dex ]
mv merged/classes.dex assets/lspatch/loader.dex
"$DEXDUMP" -d assets/lspatch/loader.dex >loader.txt
python3 - <<EOF
import hashlib, re, struct, zlib
dex = bytearray(open("assets/lspatch/loader.dex", "rb").read())
strings, protos = [struct.unpack_from("<II", dex, at) for at in (56, 72)]
types, _, methods, _ = [struct.unpack_from("<II", dex, at) for at in (64, 80, 88, 96)]
def text(i):
    at = struct.unpack_from("<I", dex, strings[1] + 4 * i)[0]
    while dex[at] & 0x80: at += 1
    return bytes(dex[at + 1:dex.index(0, at + 1)]).decode("utf-8", "replace")
kept = [i for i in range(methods[0]) for c, p, n in [struct.unpack_from("<HHI", dex, methods[1] + 8 * i)]
        if text(struct.unpack_from("<I", dex, types[1] + 4 * c)[0]) == "Lxposed/dummy/Kept;" and text(n) == "whole"]
assert len(kept) == 1, kept
owner = changed = None; changed = 0
for line in open("loader.txt", errors="replace"):
    if "Class descriptor" in line: owner = line.split("'")[1]
    call = re.match(r"([0-9a-f]+): 7120 .*invoke-static .* Ljava/nio/file/Files;.exists:", line)
    if call and owner.startswith("Lorg/lsposed/lspatch/"):
        struct.pack_into("<H", dex, int(call[1], 16) + 2, kept[0]); changed += 1
assert changed == 2, changed
dex[12:32] = hashlib.sha1(dex[32:]).digest()
struct.pack_into("<I", dex, 8, zlib.adler32(dex[12:]))
open("assets/lspatch/loader.dex", "wb").write(dex)
EOF
"$DEXDUMP" -d assets/lspatch/loader.dex | grep -c "xposed/dummy/Kept;.whole" >/dev/null
zip -q classes.jar assets/lspatch/loader.dex
zip -q "$AAR" classes.jar
echo "done: $("$DEXDUMP" assets/lspatch/loader.dex | grep -c 'Class descriptor') classes"
