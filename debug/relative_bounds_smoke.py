#!/usr/bin/env python3
"""Compile the production RelativeLayout.onLayout body with small test doubles.
This tests the geometric regression and rollback mode, not APK rendering.
"""
from pathlib import Path
import os
import subprocess
import tempfile

root = Path.cwd()
src = (root / 'runtime/java/android/widget/RelativeLayout.java').read_text()
view = (root / 'runtime/java/android/view/View.java').read_text()
start = src.index('    protected void onLayout(boolean changed, int l, int t, int r, int b) {')
end = src.index('\n    private static final int[] EMPTY_RULES', start)
body = src[start:end]
start = src.index('    private static final boolean MACAPK_RL_STRICT_BOUNDS =')
end = src.index('    /** Measure-space rule solver', start)
helpers = src[start:end]
start = view.index('        if (!MACAPK_KEEP_ZERO_MEASURE || !macapkMeasuredDimensionSet) {')
end = view.index('\n        onLayout(true, l, t, r, b);', start)
zero = view[start:end]

java = '''import java.util.*;
class Rect { int left, top, right, bottom; Rect() {} Rect(int l,int t,int r,int b){left=l;top=t;right=r;bottom=b;} }
class Gravity {
 static final int START=3, TOP=48, RELATIVE_HORIZONTAL_GRAVITY_MASK=7, VERTICAL_GRAVITY_MASK=112;
 static void apply(int g,int w,int h,Rect a,Rect b){b.left=a.left;b.top=a.top;b.right=b.left+w;b.bottom=b.top+h;}
}
class View {
 static final int GONE=8; int id, vis, l,t,r,b, mw,mh;
 ViewGroup.LayoutParams lp;
 View() {}
 View(int i,int w,int h,ViewGroup.LayoutParams p){id=i;mw=w;mh=h;lp=p;}
 int getId(){return id;} int getVisibility(){return vis;}
 int getMeasuredWidth(){return mw;} int getMeasuredHeight(){return mh;}
 int getMinimumWidth(){return 0;} int getMinimumHeight(){return 0;}
 int getLeft(){return l;} int getTop(){return t;} int getRight(){return r;} int getBottom(){return b;}
 int getBaseline(){return -1;} int getLayoutDirection(){return 0;}
 ViewGroup.LayoutParams getLayoutParams(){return lp;}
 void layout(int a,int c,int d,int e){l=a;t=c;r=d;b=e;}
}
class ViewGroup extends View {
 static class LayoutParams {static final int MATCH_PARENT=-1, WRAP_CONTENT=-2; int width,height; LayoutParams(int w,int h){width=w;height=h;}}
 ArrayList<View> children=new ArrayList<>(); int getChildCount(){return children.size();}
 View getChildAt(int i){return children.get(i);} int getPaddingLeft(){return 0;} int getPaddingRight(){return 0;}
 int getPaddingTop(){return 0;} int getPaddingBottom(){return 0;}
}
class RelativeHarness extends ViewGroup {
 static final int TRUE=-1, LEFT_OF=0, RIGHT_OF=1, ABOVE=2, BELOW=3, ALIGN_BASELINE=4, ALIGN_LEFT=5,
 ALIGN_TOP=6, ALIGN_RIGHT=7, ALIGN_BOTTOM=8, ALIGN_PARENT_LEFT=9, ALIGN_PARENT_TOP=10, ALIGN_PARENT_RIGHT=11,
 ALIGN_PARENT_BOTTOM=12, CENTER_IN_PARENT=13, CENTER_HORIZONTAL=14, CENTER_VERTICAL=15;
 static final int[] EMPTY_RULES=new int[22]; static final boolean NORULE_TOPLEFT=true;
 static final String ENV_MACAPK_TRACE_RL=null; int mGravity=Gravity.START|Gravity.TOP;
 static class LayoutParams extends ViewGroup.LayoutParams {
  int[] mRules=new int[22]; int leftMargin,rightMargin,topMargin,bottomMargin;
  LayoutParams(int w,int h){super(w,h);} void resolveLayoutDirection(int i){}
 }
 View add(int id,int w,int h,int mw,int mh,int vis){View v=new View(id,mw,mh,new LayoutParams(w,h));v.vis=vis;children.add(v);return v;}
 LayoutParams params(View v){return (LayoutParams)v.lp;}
 void rule(View v,int r,int a){params(v).mRules[r]=a;}
 int macapkRelatedIndex(int[] rules,int rel){int id=rules[rel];if(id<=0)return -1;for(int i=0;i<children.size();i++)if(children.get(i).id==id&&children.get(i).vis!=View.GONE)return i;return -1;}
 int macapkAnchorMargin(int i,int rule){LayoutParams p=params(children.get(i));return switch(rule){case BELOW->p.bottomMargin;case ABOVE->p.topMargin;case RIGHT_OF->p.rightMargin;case LEFT_OF->p.leftMargin;default->0;};}
 static int macapkCenterOffset(int p,int c){return (p-c)/2;}
 static int macapkBaselineTop(int a,int b,int c){return a+b-(c<0?0:c);}
 // HELPERS
 // LAYOUT
}
class MeasureHarness {
 static final boolean MACAPK_KEEP_ZERO_MEASURE="1".equals(System.getenv("MACAPK_RL_STRICT_BOUNDS"));
 static final int MEASURED_SIZE_MASK=0xffffff; int measuredWidth,measuredHeight;
 boolean macapkMeasuredDimensionSet;
 void adjust(int newW,int newH){
 // ZERO
 }
}
public class Probe {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 public static void main(String[] args){
  boolean strict="1".equals(System.getenv("MACAPK_RL_STRICT_BOUNDS"));
  RelativeHarness g=new RelativeHarness();
  g.add(1,-2,-2,96,96,8);g.add(2,-2,-2,96,96,8);
  View status=g.add(3,-1,0,2940,0,0);
  View video=g.add(4,800,450,800,450,0);
  var vp=g.params(video); vp.leftMargin=vp.topMargin=vp.rightMargin=vp.bottomMargin=32;
  g.rule(video,RelativeHarness.BELOW,3);
  View title=g.add(5,-2,-2,160,54,0);
  g.rule(title,RelativeHarness.RIGHT_OF,4);g.rule(title,RelativeHarness.ALIGN_TOP,4);
  View bad=g.add(6,-2,-2,30,40,0);
  g.rule(bad,RelativeHarness.BELOW,4);g.rule(bad,RelativeHarness.ALIGN_BOTTOM,3);
  View zeroWrap=g.add(7,-1,-2,2940,0,0);
  for(int i=8;i<=11;i++)g.add(i,-2,-2,50,25,0);
  g.onLayout(true,0,0,2940,1680);
  if(strict){
   check(status.b-status.t==0,"explicit zero status must remain zero");
   check(zeroWrap.b-zeroWrap.t==0,"measured wrap zero must remain zero");
   check(video.l==32&&video.t==32&&video.r-video.l==800&&video.b-video.t==450,"video bounds preserved: "+video.l+","+video.t+"-"+video.r+","+video.b);
   check(title.l==864&&title.t==32,"sibling anchors preserved");
   check(bad.b==bad.t,"inverted child locally collapsed");
   check(g.getChildAt(0).b==0,"GONE child not restacked");
  }else{
   check(video.b-video.t==152,"legacy 11-child equal-stack reproduced");
  }
  MeasureHarness m=new MeasureHarness();m.macapkMeasuredDimensionSet=true;m.measuredWidth=2940;m.measuredHeight=0;m.adjust(2940,152);
  check(m.measuredHeight==(strict?0:152),"measured-zero preservation and rollback");
  m.macapkMeasuredDimensionSet=false;m.measuredHeight=0;m.adjust(2940,24);
  check(m.measuredHeight==24,"unmeasured legacy fallback retained");
  System.out.println("RelativeLayout production-method regression PASS strict="+strict);
 }
}
'''.replace('// HELPERS', helpers).replace('// LAYOUT', body).replace('// ZERO',zero)

with tempfile.TemporaryDirectory() as td:
    p=Path(td)
    (p/'Probe.java').write_text(java)
    log=p/'com/macapk/loader/NativeLog.java';log.parent.mkdir(parents=True)
    log.write_text('package com.macapk.loader; public class NativeLog {public static void i(String a,String b){} }')
    jdk=os.environ.get('JAVA_HOME')
    javac=str(Path(jdk)/'bin/javac') if jdk else 'javac'
    jvm=str(Path(jdk)/'bin/java') if jdk else 'java'
    subprocess.run([javac,'-encoding','UTF-8','-d',str(p/'classes'),str(p/'Probe.java'),str(log)],check=True)
    for v in ['0','1']:
        env=os.environ.copy();env['MACAPK_RL_STRICT_BOUNDS']=v;env['MACAPK_RL_TRACE_BOUNDS']='1'
        subprocess.run([jvm,'-cp',str(p/'classes'),'Probe'],env=env,check=True)
