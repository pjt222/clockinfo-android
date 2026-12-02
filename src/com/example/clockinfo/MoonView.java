package com.example.clockinfo;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.view.View;

/**
 * Renders a realistic moon: an orthographic projection of NASA's LRO colour map
 * (CGI Moon Kit, NASA Scientific Visualization Studio, public domain), lit from
 * the current phase angle with the Lommel-Seeliger law (the reason the real full
 * moon looks evenly bright instead of like a shaded ball) plus faint earthshine.
 */
public class MoonView extends View {
    private static int[] texture;          // shared, decoded once
    private static int texW, texH;

    private double theta = Math.PI;        // phase angle: 0 = new, PI = full
    private boolean southern;              // view as seen from the southern hemisphere
    private Bitmap frame;
    private double renderedTheta = Double.NaN;
    private boolean renderedSouthern;

    public MoonView(Context c) {
        super(c);
        if (texture == null) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            Bitmap b = BitmapFactory.decodeResource(c.getResources(), R.drawable.moon_map, o);
            texW = b.getWidth();
            texH = b.getHeight();
            texture = new int[texW * texH];
            b.getPixels(texture, 0, texW, 0, 0, texW, texH);
            b.recycle();
        }
    }

    /** @param age days since new moon; @param southern flip for southern-hemisphere viewers */
    public void setPhase(double age, double synodicMonth, boolean southern) {
        double t = 2 * Math.PI * age / synodicMonth;
        // Re-render only on a visible change (~0.25° of phase, i.e. every ~30 min)
        if (Math.abs(t - renderedTheta) < 0.0044 && southern == renderedSouthern) return;
        this.theta = t;
        this.southern = southern;
        frame = null;
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        // Square, as large as the available height allows (but never wider than available)
        int h = MeasureSpec.getSize(hSpec);
        int w = MeasureSpec.getSize(wSpec);
        int s = MeasureSpec.getMode(wSpec) == MeasureSpec.UNSPECIFIED ? h : Math.min(h, w);
        setMeasuredDimension(s, s);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) { frame = null; }

    @Override
    protected void onDraw(Canvas canvas) {
        int s = Math.min(getWidth(), getHeight());
        if (s <= 0) return;
        if (frame == null || frame.getWidth() != s) {
            frame = render(s, theta, southern);
            renderedTheta = theta;
            renderedSouthern = southern;
        }
        canvas.drawBitmap(frame, 0, 0, null);
    }

    private static Bitmap render(int size, double theta, boolean south) {
        int[] px = new int[size * size];
        double sx = Math.sin(theta), sz = -Math.cos(theta);   // sun direction; waxing = lit on the right
        double r = size / 2.0;
        for (int j = 0; j < size; j++) {
            double y = (r - (j + 0.5)) / r;
            for (int i = 0; i < size; i++) {
                double x = (i + 0.5 - r) / r;
                double d2 = x * x + y * y;
                double d = Math.sqrt(d2);
                if (d > 1 + 1 / r) continue;                       // outside the disc: transparent
                double z = Math.sqrt(Math.max(0, 1 - d2));
                double vx = south ? -x : x, vy = south ? -y : y;  // southern view = rotated 180°
                double lat = Math.asin(Math.max(-1, Math.min(1, vy)));
                double lon = Math.atan2(vx, z);
                int u = (int) ((lon / (2 * Math.PI) + 0.5) * texW) % texW;
                if (u < 0) u += texW;
                int v = Math.min(texH - 1, Math.max(0, (int) ((0.5 - lat / Math.PI) * texH)));
                int c = texture[v * texW + u];

                double mu0 = x * sx + z * sz;                       // cos(incidence)
                double lit = mu0 > 0 ? 2 * mu0 / (mu0 + z + 1e-6) : 0; // Lommel-Seeliger
                lit *= Math.min(1, Math.max(0, (mu0 + 0.02) / 0.06)); // soft terminator
                double light = Math.min(1.5, lit * 1.4) + 0.06;     // gain for small display + earthshine

                int R = (int) Math.min(255, ((c >> 16) & 255) * light);
                int G = (int) Math.min(255, ((c >> 8) & 255) * light);
                int B = (int) Math.min(255, (c & 255) * light);
                int a = (int) (255 * Math.max(0, Math.min(1, (1 - d) * r + 0.5)));  // anti-aliased rim
                px[j * size + i] = (a << 24) | (R << 16) | (G << 8) | B;
            }
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888);
    }
}
