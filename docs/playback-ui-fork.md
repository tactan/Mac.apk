# Playback and UI follow-up (experimental)

Based on the first dynamic DEX/JNI fork release. Retains its patches.

- Implement Android `Os.rename(String,String)` using the host POSIX rename syscall,
  preserving atomic move and replacement semantics; translate relevant Darwin errno
  values to Android/Linux values and accept standard UTF-8 filesystem paths.
- Do not publish a Service whose onCreate failed. Diagnostic rollback:
  `MACAPK_PUBLISH_FAILED_SERVICE=1`. A subsequent start may retry creation.
- Under `MACAPK_DUMP_TREE_EVERY`, add visibility, clip, transition alpha, child
  count, scroll and drawable-bound diagnostics. `MACAPK_TRACE_UI_PAINT=1` logs a
  bounded set of draw-child skips. `MACAPK_RV_POST_MEASURE=0` optionally bypasses
  the runtime's extra post-layout RecyclerView measure pump, leaving normal
  layout in place. All UI changes are diagnostic or opt-in; no forced list heights.
- Build and verify a synthetic rename regression on the macOS runner; retain the
  previous resource/JNI regression. Actual guest playback and UI are not yet verified.

Recommended UI baseline: `MACAPK_LOUD_CATCH=1`, `MACAPK_DUMP_TREE_EVERY=120`,
`MACAPK_TRACE_UI_PAINT=1`, `MACAPK_TRACE_RV=1`, `MACAPK_TEXT_DUMP=0`.
Compare runs with damage/cull disabled, then clip/order/dispatch toggles, then
post-measure disabled. Change one family at a time and restore defaults afterwards.
Do not publish application logs or screen dumps without review.
