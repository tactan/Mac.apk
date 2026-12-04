// android.view.ViewPropertyAnimator -- Tier 3 M7: the fluent View.animate()
// builder. Pending fluent calls auto-start at the next main-loop opportunity.
// Each chained call (translationX/alpha/rotation/...) records
// a target; start() captures the view's current value for each, runs a
// Choreographer-driven ValueAnimator(0->1), and on every vsync sets each property
// = start + (target - start) * interpolatedFraction. Translation/scale/rotation
// are rendered via the View 2D transform (ViewGroup.dispatchDraw); alpha updates
// the View's alpha. Gated on MACAPK_REAL_LOOPER: flag-OFF keeps the historical
// snap-to-end (apply final values + run start/end actions immediately), so the
// shipped build is unchanged.
package android.view;

import java.util.ArrayList;

public class ViewPropertyAnimator {
    private final View target;
    private long durationMs = 300L;          // AOSP ViewPropertyAnimator default
    private long startDelayMs = 0L;
    // AOSP declares this android.animation.TimeInterpolator (NOT the narrower
    // android.view.animation.Interpolator every app compiles against via
    // View.animate().setInterpolator(...)); javac resolves call sites to the
    // TimeInterpolator descriptor regardless of the static type of the
    // argument passed, so a narrower parameter type here is a NoSuchMethodError
    // at every call site, not just a type restriction.
    private android.animation.TimeInterpolator interpolator;
    private Runnable startAction, endAction;
    private android.animation.Animator.AnimatorListener listener;
    private android.animation.ValueAnimator.AnimatorUpdateListener updateListener;

    // kind: 0 x, 1 y, 2 translationX, 3 translationY, 4 scaleX, 5 scaleY, 6 alpha,
    // 7 rotation, 8 rotationX, 9 rotationY, 10 translationZ, 11 z
    private static final class Prop {
        final int kind; final float value; final boolean by;
        Prop(int k, float v, boolean b) { kind = k; value = v; by = b; }
    }
    private final ArrayList<Prop> props = new ArrayList<>();

    public ViewPropertyAnimator() { this.target = null; }
    public ViewPropertyAnimator(View target) { this.target = target; }

    // AOSP ViewPropertyAnimator starts on the next event/frame even when
    // callers omit start(). Keep one pending batch per View; a posted starter
    // must read the duration/listeners only after the fluent chain returns.
    private static final boolean AUTO = !"0".equals(System.getenv("MACAPK_VPA_AUTOSTART"));
    private static final boolean TRACE = "1".equals(System.getenv("MACAPK_VPA_TRACE"));
    private static final java.util.concurrent.atomic.AtomicInteger TRACE_COUNT =
            new java.util.concurrent.atomic.AtomicInteger();
    private boolean starterPosted;
    private final Runnable starter = () -> {
        starterPosted = false;
        start();
    };
    private final ArrayList<Run> active = new ArrayList<>();

    private static final class Motion {
        final int kind;
        final float start, end;
        Motion(int kind, float start, float end) {
            this.kind = kind; this.start = start; this.end = end;
        }
    }
    private static final class Run {
        final ArrayList<Motion> motions = new ArrayList<>();
        android.animation.ValueAnimator animator;
        boolean cancelled;
    }
    private void trace(String event, int count) {
        if (TRACE && TRACE_COUNT.getAndIncrement() < 500 && target != null) {
            com.macapk.loader.NativeLog.i("Mac.apk.VPA", event + " view="
                    + target.getClass().getName() + "@"
                    + Integer.toHexString(System.identityHashCode(target))
                    + " id=0x" + Integer.toHexString(target.getId())
                    + " alpha=" + target.getAlpha() + " ty=" + target.getTranslationY()
                    + " properties=" + count);
        }
    }
    private void removeStarter() {
        if (starterPosted && target != null) target.removeCallbacks(starter);
        starterPosted = false;
    }
    private void scheduleStarter() {
        if (AUTO && target != null && !starterPosted) {
            starterPosted = true;
            target.postOnAnimation(starter);
        }
    }
    private ViewPropertyAnimator add(int kind, float v, boolean by) {
        // Replace pending requests for the same property, and accumulate
        // relative calls against the pending endpoint when they are chained.
        for (int i = props.size() - 1; i >= 0; i--) {
            Prop p = props.get(i);
            if (p.kind == kind) {
                if (by) { v += p.value; by = p.by; }
                props.remove(i);
                break;
            }
        }
        props.add(new Prop(kind, v, by));
        // Cancel only the conflicting property, not independent properties
        // still animating in the old batch. If none remain, cancel the batch.
        for (Run run : new ArrayList<>(active)) {
            boolean removed = run.motions.removeIf(m -> m.kind == kind);
            if (removed && run.motions.isEmpty()) run.animator.cancel();
        }
        trace("queue", props.size());
        scheduleStarter();
        return this;
    }
    public ViewPropertyAnimator x(float v)               { return add(0, v, false); }
    public ViewPropertyAnimator y(float v)               { return add(1, v, false); }
    public ViewPropertyAnimator xBy(float v)             { return add(0, v, true); }
    public ViewPropertyAnimator yBy(float v)             { return add(1, v, true); }
    public ViewPropertyAnimator translationX(float v)    { return add(2, v, false); }
    public ViewPropertyAnimator translationY(float v)    { return add(3, v, false); }
    public ViewPropertyAnimator translationXBy(float v)  { return add(2, v, true); }
    public ViewPropertyAnimator translationYBy(float v)  { return add(3, v, true); }
    public ViewPropertyAnimator scaleX(float v)          { return add(4, v, false); }
    public ViewPropertyAnimator scaleY(float v)          { return add(5, v, false); }
    public ViewPropertyAnimator scaleXBy(float v)        { return add(4, v, true); }
    public ViewPropertyAnimator scaleYBy(float v)        { return add(5, v, true); }
    public ViewPropertyAnimator alpha(float v)           { return add(6, v, false); }
    public ViewPropertyAnimator alphaBy(float v)         { return add(6, v, true); }
    public ViewPropertyAnimator rotation(float v)        { return add(7, v, false); }
    public ViewPropertyAnimator rotationBy(float v)      { return add(7, v, true); }
    public ViewPropertyAnimator rotationX(float v)       { return add(8, v, false); }
    public ViewPropertyAnimator rotationXBy(float v)     { return add(8, v, true); }
    public ViewPropertyAnimator rotationY(float v)       { return add(9, v, false); }
    public ViewPropertyAnimator rotationYBy(float v)     { return add(9, v, true); }
    public ViewPropertyAnimator translationZ(float v)    { return add(10, v, false); }
    public ViewPropertyAnimator translationZBy(float v)  { return add(10, v, true); }
    public ViewPropertyAnimator z(float v)               { return add(11, v, false); }
    public ViewPropertyAnimator zBy(float v)              { return add(11, v, true); }
    public ViewPropertyAnimator setDuration(long ms)     { durationMs = Math.max(0, ms); return this; }
    public ViewPropertyAnimator setStartDelay(long ms)   { startDelayMs = Math.max(0, ms); return this; }
    public ViewPropertyAnimator setInterpolator(android.animation.TimeInterpolator i) { interpolator = i; return this; }
    public android.animation.TimeInterpolator getInterpolator() { return interpolator; }
    public ViewPropertyAnimator setListener(android.animation.Animator.AnimatorListener l) { listener = l; return this; }
    public ViewPropertyAnimator setUpdateListener(android.animation.ValueAnimator.AnimatorUpdateListener l) { updateListener = l; return this; }
    public ViewPropertyAnimator withStartAction(Runnable r) { startAction = r; return this; }
    public ViewPropertyAnimator withEndAction(Runnable r)   { endAction = r; return this; }
    // AOSP: sets LAYER_TYPE_HARDWARE for the animation's duration and restores
    // it afterward, so translucency/rotation composite cleanly through a GL
    // layer. Mac.apk already composites every View through Metal/ANGLE
    // regardless of layer type, so there is no rendering-cost model here for
    // the hint to change -- an honest no-op keeps the fluent chain working
    // without inventing behavior Mac.apk can't back up.
    public ViewPropertyAnimator withLayer() { return this; }

    private float getProp(int kind) {
        switch (kind) {
            case 0: return target.getX();
            case 1: return target.getY();
            case 2: return target.getTranslationX();
            case 3: return target.getTranslationY();
            case 4: return target.getScaleX();
            case 5: return target.getScaleY();
            case 6: return target.getAlpha();
            case 7: return target.getRotation();
            case 8: return target.getRotationX();
            case 9: return target.getRotationY();
            case 10: return target.getTranslationZ();
            case 11: return target.getZ();
            default: return 0f;
        }
    }
    private void setProp(int kind, float v) {
        switch (kind) {
            case 0: target.setX(v); break;
            case 1: target.setY(v); break;
            case 2: target.setTranslationX(v); break;
            case 3: target.setTranslationY(v); break;
            case 4: target.setScaleX(v); break;
            case 5: target.setScaleY(v); break;
            case 6: target.setAlpha(v); break;
            case 7: target.setRotation(v); break;
            case 8: target.setRotationX(v); break;
            case 9: target.setRotationY(v); break;
            case 10: target.setTranslationZ(v); break;
            case 11: target.setZ(v); break;
            default: break;
        }
    }

    public void start() {
        removeStarter();
        if (target == null) { props.clear(); startAction = null; endAction = null; return; }
        // start() after an auto-start is harmless: never replay old properties.
        if (props.isEmpty() && startAction == null && endAction == null) return;
        final ArrayList<Prop> pending = new ArrayList<>(props);
        props.clear();
        final Runnable onStart = startAction, onEnd = endAction;
        startAction = null; endAction = null;
        final android.animation.Animator.AnimatorListener runListener = listener;
        final android.animation.ValueAnimator.AnimatorUpdateListener runUpdate = updateListener;
        final Run run = new Run();
        for (Prop p : pending) {
            float s = getProp(p.kind);
            run.motions.add(new Motion(p.kind, s, p.by ? s + p.value : p.value));
        }
        final android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
        run.animator = a;
        a.setDuration(durationMs);
        a.setStartDelay(startDelayMs);
        if (interpolator != null) a.setInterpolator(interpolator);
        active.add(run);
        trace("start duration=" + durationMs + " delay=" + startDelayMs, run.motions.size());
        a.addUpdateListener(value -> {
            if (run.cancelled) return;
            float f = value.getAnimatedFraction();
            for (Motion m : new ArrayList<>(run.motions)) {
                if (run.motions.contains(m)) setProp(m.kind, m.start + (m.end - m.start) * f);
            }
        });
        if (runUpdate != null) a.addUpdateListener(runUpdate);
        a.addListener(new android.animation.Animator.AnimatorListenerAdapter() {
            @Override public void onAnimationStart(android.animation.Animator ignored) {
                if (!run.cancelled && onStart != null) runAction("startAction", onStart);
                trace("begin", run.motions.size());
            }
            @Override public void onAnimationCancel(android.animation.Animator ignored) {
                run.cancelled = true;
                trace("cancel", run.motions.size());
            }
            @Override public void onAnimationEnd(android.animation.Animator ignored) {
                active.remove(run);
                // ValueAnimator has already applied its last interpolated value.
                // A cancelled animation must NOT jump to its endpoint or run the
                // end action. This is particularly important for recycled views.
                trace(run.cancelled ? "cancelled-end" : "end", run.motions.size());
                if (!run.cancelled && onEnd != null) runAction("endAction", onEnd);
            }
        });
        if (runListener != null) a.addListener(runListener);
        try { a.start(); }
        catch (RuntimeException | Error failure) {
            active.remove(run);
            throw failure;
        }
    }

    private static void runAction(String site, Runnable r) {
        try { r.run(); }
        catch (Throwable t) { com.macapk.loader.GfxTrace.caught("ViewPropertyAnimator." + site, t); }
    }

    public void cancel() {
        removeStarter();
        props.clear();
        startAction = null;
        endAction = null;
        for (Run run : new ArrayList<>(active)) {
            run.cancelled = true;
            run.animator.cancel();
        }
    }

    public long getDuration() { return durationMs; }
    public long getStartDelay() { return startDelayMs; }
}
