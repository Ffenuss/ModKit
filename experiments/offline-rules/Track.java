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
        Match m=model.match;
        if(m!=null){
            p.setColor(0xffec72df);
            float dx=w*(.06f+m.drone/1000f);
            c.drawRect(dx-.025f*w,.28f*h,dx+.025f*w,.4f*h,p);
            p.setColor(0xffffd549);
            for(int i=0;i<3;i++) if((m.crystals&(1<<i))==0)
                c.drawCircle(w*(.06f+Match.crystal(i)/1000f),.55f*h,.018f*w,p);
            if(m.policy.training()){
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(5);
                c.drawCircle(x,.62f*h,.05f*w,p);
                p.setStyle(Paint.Style.FILL);
            }
            p.setColor(0xff83eba7);
            for(int i=0;i<Integer.bitCount(m.cards);i++)
                c.drawRect(w*(.04f+i*.06f),h*.82f,w*(.08f+i*.06f),h*.97f,p);
            if(m.score>=60) c.drawCircle(.5f*w,.12f*h,.018f*w,p);
        }
        if(t<1){
            p.setColor(0xffffec98);
            c.drawCircle(x+(.92f*w-x)*t,.60f*h,.012f*w,p);
            postInvalidateOnAnimation();
        }
    }
}
