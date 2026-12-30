package ru.evgenij.warpapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import java.util.Random;

// 2D cartoon: miner digs tunnel through mountain (RKN logo on glacier),
// then train with app wagons rides through. (Evgenij 30.12.2026)
public class AnimView extends View {
    public volatile int mode = 0; // 0 idle, 1 digging, 2 train
    long start = System.currentTimeMillis();
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    float sc;

    public AnimView(Context c) { super(c); }

    public void setMode(int m) {
        if (mode != m) { mode = m; start = System.currentTimeMillis(); }
        postInvalidate();
    }

    float X(float v) { return v * sc; }
    void poly(Canvas cv, float[] pts, int color) {
        Path path = new Path();
        path.moveTo(X(pts[0]), X(pts[1]));
        for (int i = 2; i < pts.length; i += 2) path.lineTo(X(pts[i]), X(pts[i + 1]));
        path.close();
        p.setColor(color); p.setStyle(Paint.Style.FILL);
        cv.drawPath(path, p);
    }
    void rect(Canvas cv, float x, float y, float w, float h, int color) {
        p.setColor(color); p.setStyle(Paint.Style.FILL);
        cv.drawRect(X(x), X(y), X(x + w), X(y + h), p);
    }
    void rrect(Canvas cv, float x, float y, float w, float h, float r, int color) {
        p.setColor(color); p.setStyle(Paint.Style.FILL);
        cv.drawRoundRect(new RectF(X(x), X(y), X(x + w), X(y + h)), X(r), X(r), p);
    }
    void oval(Canvas cv, float x, float y, float w, float h, int color) {
        p.setColor(color); p.setStyle(Paint.Style.FILL);
        cv.drawOval(new RectF(X(x), X(y), X(x + w), X(y + h)), p);
    }
    void line(Canvas cv, float x1, float y1, float x2, float y2, float w, int color) {
        p.setColor(color); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(X(w));
        p.setStrokeCap(Paint.Cap.ROUND);
        cv.drawLine(X(x1), X(y1), X(x2), X(y2), p);
        p.setStyle(Paint.Style.FILL);
    }
    void text(Canvas cv, String t, float x, float y, float size, int color) {
        p.setColor(color); p.setTextSize(X(size)); p.setFakeBoldText(true);
        cv.drawText(t, X(x), X(y), p);
    }

    @Override protected void onDraw(Canvas cv) {
        sc = getWidth() / 1280f;
        // sky, sun, clouds
        rect(cv, 0, 0, 1280, 575, Color.rgb(140, 205, 240));
        oval(cv, 70, 50, 100, 100, Color.rgb(255, 215, 0));
        for (float[] c : new float[][]{{320, 90}, {950, 75}}) {
            oval(cv, c[0], c[1], 170, 55, Color.WHITE);
            oval(cv, c[0] + 40, c[1] - 30, 90, 65, Color.WHITE);
        }
        // mountain
        poly(cv, new float[]{640,110, 240,575, 1040,575}, Color.rgb(130,135,150));
        poly(cv, new float[]{640,110, 640,575, 1040,575}, Color.rgb(105,110,128));
        // glacier
        poly(cv, new float[]{640,110, 525,280, 570,315, 605,295, 640,340, 680,300, 715,325, 755,280}, Color.WHITE);
        // RKN logo
        float cx = 640, cy = 295;
        poly(cv, new float[]{cx-62,cy+31, cx-62,cy-31, cx,cy-62, cx+31,cy-31, cx+12,cy-31, cx,cy-43, cx-43,cy, cx-43,cy+12}, Color.rgb(0,145,205));
        poly(cv, new float[]{cx+62,cy-31, cx+62,cy+31, cx,cy+62, cx-31,cy+31, cx-12,cy+31, cx,cy+43, cx+43,cy, cx+43,cy-12}, Color.rgb(0,70,140));
        poly(cv, new float[]{cx,cy-24, cx+24,cy, cx,cy+24, cx-24,cy}, Color.rgb(0,70,140));
        // ground, rails, pines
        rect(cv, 0, 575, 1280, 145, Color.rgb(120,85,50));
        rect(cv, 0, 575, 1280, 23, Color.rgb(70,170,80));
        rect(cv, 0, 660, 1280, 10, Color.rgb(70,70,70));
        for (int x = 0; x < 1280; x += 62) rect(cv, x, 670, 38, 14, Color.rgb(95,65,38));
        for (float[] t : new float[][]{{170,520},{1090,530}}) {
            rect(cv, t[0]-7, t[1], 14, 45, Color.rgb(110,70,35));
            poly(cv, new float[]{t[0]-42,t[1]+5, t[0]+42,t[1]+5, t[0],t[1]-70}, Color.rgb(40,140,70));
            poly(cv, new float[]{t[0]-32,t[1]-38, t[0]+32,t[1]-38, t[0],t[1]-100}, Color.rgb(50,160,80));
        }

        long t = System.currentTimeMillis() - start;
        if (mode == 1) {
            float prog = Math.min(620, t / 28f);
            cutaway(cv);
            rrect(cv, 330, 520, prog, 145, 64, Color.rgb(34,25,17));
            miner(cv, 322 + prog, 528, (t / 220) % 2 == 0);
            float fx = 395 + prog;
            poly(cv, new float[]{fx,520, fx+38,545, fx+30,600, fx+42,665, fx,665}, Color.rgb(112,94,74));
            Random r = new Random(t / 120);
            for (int i = 0; i < 9; i++) {
                float rx = 390 + prog + r.nextInt(50), ry = 530 + r.nextInt(105);
                poly(cv, new float[]{rx,ry, rx+22,ry+9, rx+10,ry+26}, Color.rgb(105,105,120));
            }
        } else if (mode == 2) {
            cutaway(cv);
            rrect(cv, 330, 520, 620, 145, 64, Color.rgb(34,25,17));
            if (t < 500) {
                Random r = new Random(t / 120 + 200);
                for (int i = 0; i < 12; i++) {
                    float rx = 950 + r.nextInt(100), ry = 525 + r.nextInt(120);
                    poly(cv, new float[]{rx,ry, rx+24,ry+10, rx+11,ry+28}, Color.rgb(105,105,120));
                }
            }
            float trainX = -200 + t / 4.7f;
            if (trainX < 1450) train(cv, trainX, 560);
            else { postInvalidateDelayed(1000); return; }
        } else {
            cutaway(cv);
            miner(cv, 322, 528, false);
        }
        postInvalidateDelayed(60);
    }

    void cutaway(Canvas cv) {
        poly(cv, new float[]{300,575, 365,498, 915,498, 980,575, 980,665, 300,665}, Color.rgb(96,78,62));
        float[][] strata = {{522,110,90,70},{552,84,68,54},{582,110,90,70},{612,84,68,54},{642,110,90,70}};
        for (float[] s : strata)
            rect(cv, 305, s[0], 670, 14, Color.rgb((int)s[1], (int)s[2], (int)s[3]));
    }

    void miner(Canvas cv, float x, float y, boolean swing) {
        rect(cv, x, y+84, 20, 42, Color.rgb(50,55,85));
        rect(cv, x+32, y+84, 20, 42, Color.rgb(50,55,85));
        rect(cv, x-4, y+120, 28, 14, Color.rgb(40,30,20));
        rect(cv, x+30, y+120, 30, 14, Color.rgb(40,30,20));
        rrect(cv, x-4, y+44, 60, 48, 10, Color.rgb(0,100,190));
        rect(cv, x-4, y+44, 60, 16, Color.rgb(240,125,40));
        line(cv, x+50, y+56, x+88, swing ? y+32 : y+76, 14, Color.rgb(255,205,150));
        oval(cv, x+2, y, 52, 52, Color.rgb(255,205,150));
        p.setColor(Color.rgb(115,72,40));
        cv.drawArc(new RectF(X(x+4), X(y+20), X(x+52), X(y+60)), 0, 180, true, p);
        oval(cv, x+34, y+19, 9, 9, Color.rgb(20,20,20));
        p.setColor(Color.rgb(255,205,0));
        cv.drawArc(new RectF(X(x-6), X(y-25), X(x+62), X(y+33)), 180, 180, true, p);
        rect(cv, x-10, y+1, 76, 11, Color.rgb(240,180,0));
        oval(cv, x+19, y-19, 20, 20, Color.rgb(255,255,190));
        if (swing) {
            line(cv, x+82, y+38, x+128, y-18, 10, Color.rgb(150,95,45));
            p.setColor(Color.rgb(205,210,220)); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(X(10));
            cv.drawArc(new RectF(X(x+92), X(y-56), X(x+164), X(y+14)), 195, 150, false, p);
            p.setStyle(Paint.Style.FILL);
        } else {
            line(cv, x+82, y+70, x+136, y+102, 10, Color.rgb(150,95,45));
            p.setColor(Color.rgb(205,210,220)); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(X(10));
            cv.drawArc(new RectF(X(x+108), X(y+60), X(x+172), X(y+134)), 245, 150, false, p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    void wagon(Canvas cv, float x, float y, int color, String letter) {
        rrect(cv, x, y, 124, 70, 12, color);
        rect(cv, x+8, y+8, 108, 16, Color.WHITE);
        text(cv, letter, x+46, y+62, 44, Color.WHITE);
        for (float wx : new float[]{x+16, x+82}) {
            oval(cv, wx, y+60, 34, 34, Color.rgb(25,25,30));
            oval(cv, wx+11, y+71, 12, 12, Color.rgb(190,190,200));
        }
    }

    void train(Canvas cv, float x, float y) {
        for (int i = 0; i < 4; i++)
            oval(cv, x+6-i*26, y-58-i*22, 52, 46, Color.rgb(240,240,245));
        rrect(cv, x, y+18, 150, 60, 12, Color.rgb(40,40,50));
        rect(cv, x+96, y-34, 52, 58, Color.rgb(40,40,50));
        rrect(cv, x+104, y-24, 36, 32, 6, Color.rgb(175,225,255));
        rect(cv, x+12, y-24, 28, 44, Color.rgb(40,40,50));
        rect(cv, x, y+58, 150, 12, Color.rgb(215,35,45));
        poly(cv, new float[]{x+150,y+78, x+184,y+98, x+150,y+98}, Color.rgb(215,35,45));
        oval(cv, x+128, y+30, 18, 18, Color.rgb(255,240,170));
        for (float wx : new float[]{x+18, x+96}) {
            oval(cv, wx, y+66, 40, 40, Color.rgb(20,20,25));
            p.setColor(Color.rgb(215,35,45)); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(X(5));
            cv.drawOval(new RectF(X(wx), X(y+66), X(wx+40), X(y+106)), p);
            p.setStyle(Paint.Style.FILL);
        }
        int[] colors = {Color.rgb(255,140,0), Color.rgb(37,211,102), Color.rgb(42,171,238),
            Color.rgb(24,119,242), Color.rgb(255,0,0), Color.rgb(225,48,108)};
        String[] letters = {"Z","W","T","f","▶","◎"};
        for (int i = 0; i < colors.length; i++)
            wagon(cv, x-(i+1)*140, y+8, colors[i], letters[i]);
    }
}
