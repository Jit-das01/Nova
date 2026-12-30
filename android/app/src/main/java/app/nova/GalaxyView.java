package app.nova;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;
import java.util.Random;

/** Full-screen galaxy: nebula glow, twinkling stars and circuit orbits. */
public class GalaxyView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] stars = new float[220][4];
    private Shader sky, violet, cyan;

    public GalaxyView(Context context) {
        super(context);
        Random random = new Random(7);
        for (float[] s : stars) {
            s[0] = random.nextFloat();
            s[1] = random.nextFloat();
            s[2] = 0.6f + random.nextFloat() * 2.2f;
            s[3] = random.nextFloat() * 6.28f;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        sky = new LinearGradient(0, 0, 0, h, new int[] {0xFF070417, 0xFF120A33, 0xFF02010A}, null, Shader.TileMode.CLAMP);
        violet = new RadialGradient(w * 0.85f, h * 0.18f, w * 0.8f, 0x667C3AED, 0, Shader.TileMode.CLAMP);
        cyan = new RadialGradient(w * 0.1f, h * 0.72f, w * 0.8f, 0x4422E4FF, 0, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        float t = android.os.SystemClock.uptimeMillis() / 1000f;
        paint.setStyle(Paint.Style.FILL);
        for (Shader layer : new Shader[] {sky, violet, cyan}) {
            paint.setShader(layer);
            paint.setAlpha(255);
            canvas.drawRect(0, 0, w, h, paint);
        }
        paint.setShader(null);
        paint.setColor(0xFFFFFFFF);
        float dp = getResources().getDisplayMetrics().density;
        for (float[] s : stars) {
            paint.setAlpha((int) (110 + 130 * Math.abs(Math.sin(t + s[3]))));
            float y = (s[1] * h + t * s[2] * 3) % h;
            canvas.drawCircle(s[0] * w, y, s[2] * dp * 0.55f, paint);
        }

        float cx = w / 2f, cy = 150 * dp, pulse = 1 + 0.06f * (float) Math.sin(t * 2);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * dp);
        for (int i = 0; i < 3; i++) {
            canvas.save();
            canvas.rotate(t * (12 + i * 7) * (i == 1 ? -1 : 1) + i * 60, cx, cy);
            paint.setColor(i == 1 ? 0xFF22E4FF : 0xFFA855F7);
            float rx = (70 + i * 18) * dp, ry = (28 + i * 14) * dp;
            canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx + rx, cy, 4 * dp, paint);
            paint.setStyle(Paint.Style.STROKE);
            canvas.restore();
        }
        paint.setStyle(Paint.Style.FILL);
        float r = 62 * dp * pulse, k = r * 0.16f;
        Path star = new Path();
        star.moveTo(cx, cy - r);
        star.lineTo(cx + k, cy - k);
        star.lineTo(cx + r * 0.8f, cy);
        star.lineTo(cx + k, cy + k);
        star.lineTo(cx, cy + r);
        star.lineTo(cx - k, cy + k);
        star.lineTo(cx - r * 0.8f, cy);
        star.lineTo(cx - k, cy - k);
        star.close();
        paint.setColor(0xFFFFFFFF);
        paint.setShadowLayer(24 * dp, 0, 0, 0xFF22E4FF);
        canvas.drawPath(star, paint);
        paint.clearShadowLayer();
        postInvalidateDelayed(33);
    }
}
