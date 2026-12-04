#!/usr/bin/env python3
"""Compile actual patched VPA against deterministic JVM test doubles.
This does not exercise the real Android View/Looper or native compositor.
"""
import os
from pathlib import Path
import subprocess
import sys
import tempfile

ROOT = Path.cwd()
SRC = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / 'runtime/java/android/view/ViewPropertyAnimator.java'

STUBS = {
'android/view/View.java': '''package android.view;
import java.util.ArrayList;
public class View {
    final ArrayList<Runnable> pending = new ArrayList<>();
    public void postOnAnimation(Runnable r) { pending.add(r); }
    public boolean removeCallbacks(Runnable r) { return pending.removeIf(x -> x == r); }
    public void pump() { var list = new ArrayList<>(pending); pending.clear(); for (Runnable r:list) r.run(); }
    public int pendingCount() { return pending.size(); }
    public int getId() { return 7; }
    private ViewPropertyAnimator a;
    public ViewPropertyAnimator animate() { if (a == null) a = new ViewPropertyAnimator(this); return a; }
    // PROPERTIES
}''',
'android/animation/TimeInterpolator.java': '''package android.animation;
public interface TimeInterpolator { float getInterpolation(float input); }''',
'android/animation/Animator.java': '''package android.animation;
public class Animator {
  public interface AnimatorListener {
    default void onAnimationStart(Animator a) {}
    default void onAnimationEnd(Animator a) {}
    default void onAnimationCancel(Animator a) {}
    default void onAnimationRepeat(Animator a) {}
  }
  public static class AnimatorListenerAdapter implements AnimatorListener {}
}''',
'android/animation/ValueAnimator.java': '''package android.animation;
import java.util.ArrayList;
public class ValueAnimator extends Animator {
  public interface AnimatorUpdateListener { void onAnimationUpdate(ValueAnimator a); }
  public static final ArrayList<ValueAnimator> running = new ArrayList<>();
  public static int starts;
  public static ValueAnimator last;
  public long duration, delay;
  private float fraction;
  private boolean begun, done;
  private TimeInterpolator interpolator;
  private final ArrayList<AnimatorListener> listeners = new ArrayList<>();
  private final ArrayList<AnimatorUpdateListener> updates = new ArrayList<>();
  public static ValueAnimator ofFloat(float... v) { return new ValueAnimator(); }
  public ValueAnimator setDuration(long v) { duration = v; return this; }
  public void setStartDelay(long v) { delay = v; }
  public void setInterpolator(TimeInterpolator v) { interpolator = v; }
  public float getAnimatedFraction() { return fraction; }
  public void addUpdateListener(AnimatorUpdateListener v) { updates.add(v); }
  public void addListener(AnimatorListener v) { listeners.add(v); }
  public void start() { starts++; last=this; running.add(this); }
  public void cancel() { if(done) return; done=true; running.remove(this);
    for(var l:listeners) l.onAnimationCancel(this); for(var l:listeners) l.onAnimationEnd(this); }
  public void frame(float f) { if(done) return; if(!begun){begun=true; for(var l:listeners) l.onAnimationStart(this);}
    if(done) return;
    fraction=interpolator == null ? f : interpolator.getInterpolation(f);
    for(var u:updates) u.onAnimationUpdate(this);
    if(f>=1f && !done){done=true; running.remove(this); for(var l:listeners) l.onAnimationEnd(this);}
  }
  public static void tick(float f) { for(var a:new ArrayList<>(running)) a.frame(f); }
}''',
'com/macapk/loader/NativeLog.java': '''package com.macapk.loader; public class NativeLog { public static void i(String a,String b){} }''',
'com/macapk/loader/GfxTrace.java': '''package com.macapk.loader; public class GfxTrace { public static void caught(String a,Throwable t){ throw new AssertionError(a,t); } }''',
'android/os/Looper.java': '''package android.os; public class Looper { public static final boolean MACAPK_REAL_LOOPER = true; }''',
'Probe.java': '''import android.view.View;
import android.animation.ValueAnimator;
import android.animation.Animator;
public class Probe {
 static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 static void eq(float a,float b,String msg){check(Math.abs(a-b)<0.0001f,msg+": "+a+" != "+b);}
 public static void main(String[] args){
  View v=new View(); v.setAlpha(0f); v.setTranslationY(-8f);
  int[] hooks={0,0,0};
  v.animate().alpha(1f).translationY(0f).setDuration(100).setStartDelay(15)
   .withStartAction(()->hooks[0]++).withEndAction(()->hooks[1]++);
  check(v.pendingCount()==1,"fluent chain enqueues one starter");
  check(ValueAnimator.starts==0,"no synchronous start during fluent calls");
  v.pump(); check(ValueAnimator.starts==1,"auto-start with no explicit start");
  check(ValueAnimator.last.duration==100 && ValueAnimator.last.delay==15,"chain config captured");
  ValueAnimator.tick(.5f); eq(v.getAlpha(),.5f,"intermediate alpha"); eq(v.getTranslationY(),-4f,"intermediate translation");
  ValueAnimator.tick(1f); eq(v.getAlpha(),1f,"fade end"); eq(v.getTranslationY(),0f,"translation end");
  check(hooks[0]==1 && hooks[1]==1,"normal action counts");
  v.animate().start(); check(ValueAnimator.starts==1,"old properties not replayed");
  v.animate().alpha(.2f).withEndAction(()->hooks[1]++); v.animate().cancel(); v.pump();
  check(ValueAnimator.starts==1 && hooks[1]==1,"cancel pending starter and end action");
  v.animate().alpha(.2f).withEndAction(()->hooks[1]++).start(); v.pump();
  check(ValueAnimator.starts==2,"explicit start cancels queued duplicate");
  ValueAnimator.tick(.5f); eq(v.getAlpha(),.6f,"running fade");
  v.animate().cancel(); eq(v.getAlpha(),.6f,"cancel leaves current value");
  check(hooks[1]==1,"cancelled end action not run");
  v.animate().alpha(1f).translationY(10f).setListener(new Animator.AnimatorListenerAdapter(){
    public void onAnimationCancel(Animator a){hooks[2]++;}}).start();
  ValueAnimator.tick(.5f); eq(v.getAlpha(),.8f,"before replacement"); eq(v.getTranslationY(),5f,"independent before replacement");
  v.animate().alpha(.4f).start(); ValueAnimator.tick(1f);
  eq(v.getAlpha(),.4f,"replacement owns alpha"); eq(v.getTranslationY(),10f,"independent motion finishes");
  v.animate().translationX(5f).translationXBy(2f).translationXBy(3f); v.pump(); ValueAnimator.tick(1f);
  eq(v.getTranslationX(),10f,"pending relative calls accumulate");
  v.animate().alpha(0f).start(); ValueAnimator.tick(.5f); v.animate().alpha(1f);
  check(hooks[2]==1,"fully replaced batch cancelled once");
  v.pump(); ValueAnimator.tick(1f); eq(v.getAlpha(),1f,"new batch finishes");
  System.out.println("VPA synthetic regression PASS");
 }
}'''
}
props=['X','Y','TranslationX','TranslationY','ScaleX','ScaleY','Alpha','Rotation','RotationX','RotationY','TranslationZ','Z']
fields='\n'.join(f'private float p{p} = {"1f" if p in ("Alpha","ScaleX","ScaleY") else "0f"}; public float get{p}() {{ return p{p}; }} public void set{p}(float v) {{ p{p}=v; }}' for p in props)
STUBS['android/view/View.java']=STUBS['android/view/View.java'].replace('// PROPERTIES',fields)
with tempfile.TemporaryDirectory() as d:
    p=Path(d)
    for path,code in STUBS.items():
        out=p/path; out.parent.mkdir(parents=True,exist_ok=True); out.write_text(code)
    (p/'android/view/ViewPropertyAnimator.java').write_bytes(SRC.read_bytes())
    jdk=os.environ.get('JAVA_HOME')
    javac=str(Path(jdk)/'bin/javac') if jdk else 'javac'
    java=str(Path(jdk)/'bin/java') if jdk else 'java'
    subprocess.run([javac,'-encoding','UTF-8','-d',str(p/'classes'),*[str(x) for x in p.rglob('*.java')]],check=True)
    env=os.environ.copy(); env.pop('MACAPK_VPA_AUTOSTART',None); env.pop('MACAPK_VPA_TRACE',None)
    subprocess.run([java,'-cp',str(p/'classes'),'Probe'],check=True,env=env)
