# Experimental animator and media diagnostics (tac.vpa)

Based on v1.0.2404-tac.ui.3. Retains dynamic DEX/JNI, POSIX rename and UI diagnostics.

* View.animate() returns one animator per View. Pending property calls auto-start
  on the next posted main-loop opportunity, with the fluent chain's final settings.
  Explicit start drains the pending batch. Cancellation clears pending work and
  does not force a cancelled animation to its endpoint or invoke its end action.
  Running batches retain non-conflicting properties. This is not a full AOSP
  ViewPropertyAnimator implementation (e.g. withLayer remains the old no-op).
* MACAPK_VPA_AUTOSTART=0 disables implicit start only, not all third-release changes.
  MACAPK_VPA_TRACE=1 logs bounded queue/start/begin/end/cancel events.
* Startup prints a unique fork marker and whitelisted environment settings.
* MACAPK_MEDIA_PROBE=1 adds codec configure/start/surface switch/first render logs
  and enables the existing MediaStats counters. No media URLs are added.
* Surface(SurfaceControl), an API-29 compositor-backed constructor, is still
  unsupported. Do not fake a compositor or silently return a bare surface.
  Test MACAPK_SDK_INT=28 per app to try its older rendering/codec route.
  This is a compatibility experiment, not a claim of complete video playback.
* Synthetic tests use deterministic Java stubs to exercise the actual patched
  animator class. The macOS build still must compile the full framework and
  pass the previous dynamic DEX/JNI and POSIX rename regressions.
