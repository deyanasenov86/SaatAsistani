package com.deyan.evsaat;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Kod ile çizilen ikonlar (resim dosyası gerekmez). */
public class Icons {

    /** Yuvarlak zemin üzerinde cihaz ikonu. */
    public static class DeviceIcon extends View {
        String kind; boolean active; int color;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        public DeviceIcon(Context c, String kind, boolean active, int color) {
            super(c); this.kind = kind; this.active = active; this.color = color;
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = Math.min(w, h) / 2f, cx = w / 2f, cy = h / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(active ? color : 0xFF2C2C2E);
            c.drawCircle(cx, cy, r, p);
            int fg = active ? 0xFF000000 : 0xFF9A9AA0;
            Icons.draw(c, kind, cx, cy, r * 0.52f, fg, p);
        }
    }

    public static void draw(Canvas c, String kind, float cx, float cy, float s, int fg, Paint p) {
        p.setColor(fg);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        switch (kind) {
            case "light": {
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - s * 0.22f, s * 0.58f, p);
                Path b = new Path();
                b.moveTo(cx - s * 0.36f, cy + 0.05f * s);
                b.lineTo(cx + s * 0.36f, cy + 0.05f * s);
                b.lineTo(cx + s * 0.24f, cy + s * 0.5f);
                b.lineTo(cx - s * 0.24f, cy + s * 0.5f);
                b.close();
                c.drawPath(b, p);
                c.drawRoundRect(new RectF(cx - s * 0.26f, cy + s * 0.6f, cx + s * 0.26f, cy + s * 0.74f), s * 0.07f, s * 0.07f, p);
                c.drawRoundRect(new RectF(cx - s * 0.18f, cy + s * 0.84f, cx + s * 0.18f, cy + s * 0.96f), s * 0.06f, s * 0.06f, p);
                break;
            }
            case "plug": {
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(new RectF(cx - s * 0.62f, cy - s * 0.3f, cx + s * 0.62f, cy + s * 0.5f), s * 0.28f, s * 0.28f, p);
                c.drawRoundRect(new RectF(cx - s * 0.36f, cy - s * 0.85f, cx - s * 0.18f, cy - s * 0.2f), s * 0.08f, s * 0.08f, p);
                c.drawRoundRect(new RectF(cx + s * 0.18f, cy - s * 0.85f, cx + s * 0.36f, cy - s * 0.2f), s * 0.08f, s * 0.08f, p);
                c.drawRoundRect(new RectF(cx - s * 0.1f, cy + s * 0.4f, cx + s * 0.1f, cy + s * 0.95f), s * 0.06f, s * 0.06f, p);
                break;
            }
            case "vacuum": {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.17f);
                c.drawCircle(cx, cy, s * 0.8f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - s * 0.22f, s * 0.24f, p);
                c.drawRoundRect(new RectF(cx - s * 0.42f, cy + s * 0.22f, cx + s * 0.42f, cy + s * 0.38f), s * 0.08f, s * 0.08f, p);
                break;
            }
            case "camera": {
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - s * 0.18f, s * 0.68f, p);
                c.drawRoundRect(new RectF(cx - s * 0.5f, cy + s * 0.68f, cx + s * 0.5f, cy + s * 0.92f), s * 0.1f, s * 0.1f, p);
                c.drawRect(cx - s * 0.12f, cy + s * 0.4f, cx + s * 0.12f, cy + s * 0.75f, p);
                int old = p.getColor();
                p.setColor(fg == 0xFF000000 ? 0xFFFFFFFF : 0xFF2C2C2E);
                c.drawCircle(cx, cy - s * 0.18f, s * 0.3f, p);
                p.setColor(old);
                c.drawCircle(cx, cy - s * 0.18f, s * 0.14f, p);
                break;
            }
            case "play": {
                p.setStyle(Paint.Style.FILL);
                Path t = new Path();
                t.moveTo(cx - s * 0.4f, cy - s * 0.6f);
                t.lineTo(cx + s * 0.62f, cy);
                t.lineTo(cx - s * 0.4f, cy + s * 0.6f);
                t.close();
                c.drawPath(t, p);
                break;
            }
            case "pause": {
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(new RectF(cx - s * 0.45f, cy - s * 0.55f, cx - s * 0.12f, cy + s * 0.55f), s * 0.08f, s * 0.08f, p);
                c.drawRoundRect(new RectF(cx + s * 0.12f, cy - s * 0.55f, cx + s * 0.45f, cy + s * 0.55f), s * 0.08f, s * 0.08f, p);
                break;
            }
            case "stop": {
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(new RectF(cx - s * 0.45f, cy - s * 0.45f, cx + s * 0.45f, cy + s * 0.45f), s * 0.12f, s * 0.12f, p);
                break;
            }
            case "home": {
                p.setStyle(Paint.Style.FILL);
                Path hp = new Path();
                hp.moveTo(cx, cy - s * 0.7f);
                hp.lineTo(cx + s * 0.7f, cy - s * 0.05f);
                hp.lineTo(cx + s * 0.5f, cy - s * 0.05f);
                hp.lineTo(cx + s * 0.5f, cy + s * 0.62f);
                hp.lineTo(cx - s * 0.5f, cy + s * 0.62f);
                hp.lineTo(cx - s * 0.5f, cy - s * 0.05f);
                hp.lineTo(cx - s * 0.7f, cy - s * 0.05f);
                hp.close();
                c.drawPath(hp, p);
                break;
            }
            case "power": {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.18f);
                c.drawArc(new RectF(cx - s * 0.62f, cy - s * 0.5f, cx + s * 0.62f, cy + s * 0.74f), -60, 300, false, p);
                c.drawLine(cx, cy - s * 0.75f, cx, cy - s * 0.05f, p);
                break;
            }
            case "refresh": {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.16f);
                c.drawArc(new RectF(cx - s * 0.6f, cy - s * 0.6f, cx + s * 0.6f, cy + s * 0.6f), -40, 290, false, p);
                p.setStyle(Paint.Style.FILL);
                Path a = new Path();
                double ang = Math.toRadians(-40);
                float ex = cx + (float) Math.cos(ang) * s * 0.6f, ey = cy + (float) Math.sin(ang) * s * 0.6f;
                a.moveTo(ex - s * 0.3f, ey - s * 0.05f);
                a.lineTo(ex + s * 0.22f, ey - s * 0.25f);
                a.lineTo(ex + s * 0.12f, ey + s * 0.3f);
                a.close();
                c.drawPath(a, p);
                break;
            }
            default: {
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy, s * 0.5f, p);
            }
        }
    }

    /** Küçük aç/kapa anahtarı. */
    public static class Switch extends View {
        boolean on; int color;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        public Switch(Context c, boolean on, int color) { super(c); this.on = on; this.color = color; }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setColor(on ? color : 0xFF3A3A3C);
            c.drawRoundRect(new RectF(0, 0, w, h), h / 2, h / 2, p);
            p.setColor(0xFFFFFFFF);
            float r = h / 2 - h * 0.1f;
            c.drawCircle(on ? w - h / 2 : h / 2, h / 2, r, p);
        }
    }

    /** Yuvarlak eylem düğmesi (ikon). */
    public static class CircleButton extends View {
        String kind; int bg, fg;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        public CircleButton(Context c, String kind, int bg, int fg) { super(c); this.kind = kind; this.bg = bg; this.fg = fg; setClickable(true); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = Math.min(w, h) / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(isPressed() ? 0xFF48484A : bg);
            c.drawCircle(w / 2, h / 2, r, p);
            Icons.draw(c, kind, w / 2, h / 2, r * 0.42f, fg, p);
        }
        @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }
    }

    /** Ekran kenarı boyunca pil halkası. */
    public static class Ring extends View {
        float frac; int color;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        public Ring(Context c) { super(c); }
        public void set(float frac, int color) { this.frac = frac; this.color = color; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), d = Math.min(w, h);
            float sw = d * 0.028f, inset = d * 0.03f + sw / 2;
            RectF rf = new RectF((w - d) / 2 + inset, (h - d) / 2 + inset, (w + d) / 2 - inset, (h + d) / 2 - inset);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sw);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(0xFF1C1C1E);
            c.drawArc(rf, 0, 360, false, p);
            if (frac > 0) {
                p.setColor(color);
                c.drawArc(rf, -90, 360 * Math.min(1f, frac), false, p);
            }
        }
    }
}
