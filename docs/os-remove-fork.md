# POSIX remove compatibility (tac.os.5)

Based on 174ce1c (tac.rl.5), retaining all previous fixes.
FongMi 5.9.1 invokes android.system.Os.remove(String) during Download.discardPartial.
The missing API causes NoSuchMethodError before configuration/plugin loading completes.
Add the public void remove(String) API, NativeOs byte-array JNI bridge and registration.
Use host remove(3), no recursive deletion, preserve symlink targets, return Linux errno
using the existing rename bridge's translation. ENOENT is reported to the guest, which
can decide whether to ignore a missing partial file. No player, UI or installer changes.
Both macOS JNI regression tests and prior regressions are required by the workflow.
This is not an in-place installer fix: the GUI installer still uses per-version bundles.
