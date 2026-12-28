// SPDX-License-Identifier: MIT
package dev.modkit.offline;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.os.SystemClock;

/** Render a committed turn. Losing the surface cannot repeat a command. */
final class Track extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Arena model;
    private int from;
    private long start;
    Track(Context context,Arena arena){
        super(context);
        model=arena;
        from=model.distance;
        setContentDescription("Арена");
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    void animateFrom(int position){
        from=position;
        start=SystemClock.uptimeMillis();
        invalidate();
    }
    @Override protected void onDraw(Canvas c){
        float t=Math.min(1,(SystemClock.uptimeMillis()-start)/1000f);
        float w=getWidth(),h=getHeight();
        float x=w*(.06f+.8f*(from+(model.distance-from)*t)/800);
        c.drawColor(0xff132338);
        p.setColor(0xff235449);
        c.drawRect(.66f*w,.25f*h,.89f*w,.9f*h,p);
        p.setColor(0xff4b6178);
        c.drawRect(0,.75f*h,w,.78f*h,p);
        p.setColor(0xff47dcff);
        c.drawRect(.04f*w,.08f*h,(.04f+.004f*model.hp)*w,.16f*h,p);
        if(model.hp>0) c.drawCircle(x,.62f*h,.038f*w,p);
        p.setColor(0xffff9156);
        c.drawRect(.96f*w-.004f*w*model.tower,.08f*h,.96f*w,.16f*h,p);
        if(model.tower>0) c.drawRect(.9f*w,.32f*h,.97f*w,.75f*h,p);
        if(t<1){
            p.setColor(0xffffec98);
            c.drawCircle(x+(.92f*w-x)*t,.60f*h,.012f*w,p);
            postInvalidateOnAnimation();
        }
    }
}
