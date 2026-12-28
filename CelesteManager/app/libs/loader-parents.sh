#!/bin/bash
# Puts xposed.dummy.XResourcesSuperClass and XTypedArraySuperClass in LSPatch's loader.dex.
# LSPatch makes these two while it starts. On the first start of an app Android verifies the loader's classes
# on another thread before that: without its parent XResources is marked broken and the app dies.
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
javac --release 8 -Xlint:-options -d out $(find src -name '*.java')
"$D8" --release --min-api 28 --output merged assets/lspatch/loader.dex out/xposed/dummy/*.class
[ "$(ls merged)" = classes.dex ]
mv merged/classes.dex assets/lspatch/loader.dex
zip -q classes.jar assets/lspatch/loader.dex
zip -q "$AAR" classes.jar
echo "done: $("$DEXDUMP" assets/lspatch/loader.dex | grep -c 'Class descriptor') classes"
