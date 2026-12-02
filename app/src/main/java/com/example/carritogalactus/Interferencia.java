package com.example.carritogalactus;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

/** Fondo "sin senal": oscuro, con estatica tenue, lineas de barrido y una banda que baja lento. */
public class Interferencia extends View {
    private static final int W = 160, H = 90; // ruido en baja resolucion, se escala pixelado
    private final Bitmap ruido = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
    private final int[] px = new int[W * H];
    private final Random rnd = new Random();
    private final Rect destino = new Rect();
    private final Paint pRuido = new Paint();          // sin filtro: grano visible
    private final Paint pLinea = new Paint();
    private final Paint pBanda = new Paint();
    private float banda;

    public Interferencia(Context c, AttributeSet a) {
        super(c, a);
        pLinea.setColor(0x14000000);
        pBanda.setShader(new LinearGradient(0, 0, 0, 1, new int[]{0x00FFFFFF, 0x0FFFFFFF, 0x00FFFFFF},
                null, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        c.drawColor(0xFF0B0F1A);

        for (int i = 0; i < px.length; i++) {
            int g = 90 + rnd.nextInt(166);
            px[i] = (rnd.nextInt(22) << 24) | (g << 16) | (g << 8) | g; // alfa 0..21: sutil
        }
        ruido.setPixels(px, 0, W, 0, 0, W, H);
        destino.set(0, 0, w, h);
        c.drawBitmap(ruido, null, destino, pRuido);

        for (int y = 0; y < h; y += 6) c.drawRect(0, y, w, y + 2, pLinea);

        float alto = h * 0.25f;
        banda = (banda + h * 0.004f) % (h + alto);
        c.save();
        c.translate(0, banda - alto);
        c.scale(1, alto);
        c.drawRect(0, 0, w, 1, pBanda);
        c.restore();

        if (isShown()) postInvalidateDelayed(66); // ~15 fps; se detiene solo cuando se oculta
    }

    @Override
    protected void onVisibilityChanged(View v, int visibilidad) {
        super.onVisibilityChanged(v, visibilidad);
        if (visibilidad == VISIBLE) invalidate();
    }
}
