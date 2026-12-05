# Experimental RelativeLayout geometry fix (tac.rl)

Based on c3e7ddb (tac.vpa.4). All previous fork changes are retained.

Opt in per app with `MACAPK_RL_STRICT_BOUNDS=1`. Unset or 0 retains
legacy RelativeLayout and View.layout behavior. `MACAPK_RL_TRACE_BOUNDS=1`
logs a bounded number of invalid/zero-size and fallback events, without
logging text or media URLs. Set `MACAPK_SDK_INT=28` separately if needed.

* A rule-less child with a MATCH_PARENT axis and an explicit/legitimate
  zero on the other axis must not be expanded to the entire parent.
* Layout must not overwrite a successfully measured zero dimension.
* In strict mode, normalize inverted rule-resolved bounds on that child
  before they can corrupt sibling anchors. Do not equal-stack an entire
  RelativeLayout merely because one child has inverted bounds. Retain
  the original unresolved-child fallback and report when it is used.
* No compositor/SurfaceControl stub, no signal suppression, no APK changes,
  and no changes to decoder, native loader or launcher process management.

The synthetic smoke test exercises the actual patched onLayout method with
minimal Java doubles. It does not run the real compositor or APK. Full macOS
compilation and the prior regressions must pass before packaging/publishing.
