package dev.modkit.practice;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** A kilometre marker moves only when the game reports its new position. */
public final class PolarTrack extends View {
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Shader sky = new LinearGradient(0, 0, 0, 106, 0xff102648, 0xff4197ae, Shader.TileMode.CLAMP);
    private int km;
    private boolean turbo;

    public PolarTrack(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void update(int distance, boolean fast) {
        km = distance;
        turbo = fast;
        invalidate();
    }

    private void poly(Canvas c, int color, float... xy) {
        brush.setColor(color);
        path.reset();
        path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i+1]);
        path.close();
        c.drawPath(path, brush);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        c.save();
        c.scale(getWidth() / 360f, getHeight() / 128f);
        brush.setShader(sky);
        c.drawRoundRect(0, 0, 360, 128, 12, 12, brush);
        brush.setShader(null);
        poly(c, 0x424bf8b9, 0,23, 86,42, 213,8, 320,31, 204,21, 93,57, 0,35);
        poly(c, 0x6643fcca, 0,32, 90,47, 201,18, 245,21, 208,23, 94,51, 0,34);
        brush.setColor(0xffdaf9fb);
        for (int i = 0; i < 36; i++) c.drawCircle(9 + i * 73 % 343, 6 + i * 31 % 45, i % 4 == 0 ? 1 : .55f, brush);
        c.drawCircle(298, 26, 12, brush);
        poly(c, 0xff5b9ab8, 0,79, 45,40, 76,60, 110,37, 158,76, 222,36, 272,66, 310,47, 360,78, 360,100, 0,100);
        poly(c, 0xffd0edfa, 24,58, 45,40, 65,53, 47,49, 42,54, 38,50);
        poly(c, 0xffd0edfa, 193,54, 222,36, 249,52, 225,46, 216,52, 215,45);
        poly(c, 0xff2e6085, 0,88, 85,58, 142,90, 188,68, 267,90, 325,65, 360,71, 360,105, 0,105);
        for (int i = 0; i < 22; i++) {
            int x = 8 + i * 16;
            int y = 70 + (i * 13 % 15);
            poly(c, 0xff183c5b, x-6,99, x,y, x+6,99);
        }
        brush.setColor(0xffd3ecf7);
        c.drawRoundRect(0,91,360,128,12,12,brush);
        c.drawRect(0,91,360,112,brush);
        brush.setColor(0xff89b6ce);
        c.drawRoundRect(12,109,348,114,2,2,brush);
        int x = 24 + 15 * km;
        brush.setColor(0xff006956);
        c.drawRoundRect(12,109,x,114,2,2,brush);
        brush.setColor(0xff133550);
        c.drawRect(337,64,339,110,brush);
        poly(c, 0xffffb03e, 338,64, 313,69, 338,75);
        c.translate(x, 101);
        if (turbo) poly(c, 0xffff9a35, -13,-2, -24,0, -13,3);
        brush.setColor(0xff19314b);
        c.drawRoundRect(-17,0,17,8,4,4,brush);
        brush.setColor(0xff90b6c8);
        for (int i=-12;i<=12;i+=6) c.drawCircle(i,4,2,brush);
        poly(c, 0xfff96235, -17,0, -17,-10, -5,-10, -3,-17, 7,-17, 13,-6, 18,-5, 18,1);
        poly(c, 0xff132b48, -1,-15, 6,-15, 10,-7, -1,-7);
        brush.setColor(0xffffef9d);
        c.drawCircle(16,-3,1.8f,brush);
        c.restore();
    }
}
