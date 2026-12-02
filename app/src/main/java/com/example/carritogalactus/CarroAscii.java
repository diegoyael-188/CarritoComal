package com.example.carritogalactus;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Carro 3D dibujado con caracteres: puntos de su superficie se rotan, se proyectan en una
 * rejilla de texto con z-buffer y cada celda toma un caracter segun la luz que recibe.
 * Desconectado: tono rojizo tenue y giro lento. Conectado: verde, brillo y giro rapido.
 */
public class CarroAscii extends View {
    private static final String RAMPA_ASCII = ".,-~:;=!*#$@";
    private static final int COLUMNAS = 96;
    private static final float DISTANCIA = 6f;          // camara
    private static final float INCLINACION = 0.38f;     // vista un poco desde arriba
    private static final float[] LUZ = normalizar(-0.45f, 0.7f, -0.55f);
    private static final int COLOR_APAGADO = 0xFFA05252;
    private static final int COLOR_ACTIVO = 0xFF8DB86B;

    // Superficie del carro: posicion y normal de cada punto
    private final float[] px, py, pz, nx, ny, nz;
    private final Paint texto = new Paint(Paint.ANTI_ALIAS_FLAG);
    private char[] celdas = new char[0];
    private float[] profundidad = new float[0];
    private int filas;
    private float anchoCelda, altoLinea, escalaX, escalaY;

    private float angulo, tiempo;
    private long ultimoFrame;
    private boolean conectado;
    private int color = COLOR_APAGADO;
    private ValueAnimator transicion;

    public CarroAscii(Context c, AttributeSet a) {
        super(c, a);
        texto.setTypeface(Typeface.MONOSPACE);
        texto.setColor(color);

        List<float[]> puntos = new ArrayList<>();
        // Carroceria (perfil lateral extruido) y cabina mas angosta
        prisma(puntos, new float[]{-1.75f, -0.30f, 1.75f, -0.30f, 1.82f, 0.10f, 1.0f, 0.28f,
                -1.5f, 0.32f, -1.82f, 0.15f}, 0.80f);
        prisma(puntos, new float[]{-1.2f, 0.30f, 0.85f, 0.30f, 0.30f, 0.72f, -0.80f, 0.72f}, 0.62f);
        for (float x : new float[]{-1.1f, 1.1f})
            for (float z : new float[]{-0.84f, 0.84f}) rueda(puntos, x, -0.30f, z, 0.33f, 0.22f);

        int n = puntos.size();
        px = new float[n]; py = new float[n]; pz = new float[n];
        nx = new float[n]; ny = new float[n]; nz = new float[n];
        for (int i = 0; i < n; i++) {
            float[] p = puntos.get(i);
            px[i] = p[0]; py[i] = p[1] - 0.2f; pz[i] = p[2]; // centrado en altura
            nx[i] = p[3]; ny[i] = p[4]; nz[i] = p[5];
        }
    }

    /** Cambia de estado con transicion de color suave. */
    public void setConectado(boolean c) {
        if (c == conectado) return;
        conectado = c;
        if (transicion != null) transicion.cancel();
        transicion = ValueAnimator.ofArgb(color, c ? COLOR_ACTIVO : COLOR_APAGADO);
        transicion.setDuration(700);
        transicion.addUpdateListener(v -> color = (int) v.getAnimatedValue());
        transicion.start();
    }


    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        texto.setTextSize(100);
        float proporcion = texto.measureText("M") / 100f;      // ancho de celda / tamano
        texto.setTextSize(w / (COLUMNAS * proporcion));
        anchoCelda = texto.measureText("M");
        altoLinea = texto.getFontSpacing();
        filas = Math.max(1, (int) (h / altoLinea));
        celdas = new char[COLUMNAS * filas];
        profundidad = new float[COLUMNAS * filas];
        // Que el carro quepa al girar: radio ~2 a lo ancho, ~1.2 a lo alto
        float lejos = DISTANCIA - 2f;
        escalaX = Math.min(COLUMNAS * 0.44f * lejos / 2f, filas * 0.45f * lejos / 1.2f * altoLinea / anchoCelda);
        escalaY = escalaX * anchoCelda / altoLinea;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long ahora = System.nanoTime();
        float dt = ultimoFrame == 0 ? 0 : Math.min(0.05f, (ahora - ultimoFrame) / 1e9f);
        ultimoFrame = ahora;
        tiempo += dt;
        angulo += dt * (conectado ? 1.1f : 0.35f);
        float salto = conectado ? (float) Math.sin(tiempo * 5) * 0.04f : 0f;

        renderizar(salto);

        texto.setColor(color);
        texto.setAlpha(conectado ? 255 : 190);
        if (conectado) texto.setShadowLayer(altoLinea * 0.6f, 0, 0, color);
        else texto.clearShadowLayer();
        float x0 = (getWidth() - COLUMNAS * anchoCelda) / 2f;
        float y0 = (getHeight() - filas * altoLinea) / 2f - texto.ascent();
        for (int f = 0; f < filas; f++) {
            canvas.drawText(celdas, f * COLUMNAS, COLUMNAS, x0, y0 + f * altoLinea, texto);
        }

        if (isShown()) postInvalidateOnAnimation();
        else ultimoFrame = 0;
    }

    @Override
    protected void onVisibilityChanged(View v, int visibilidad) {
        super.onVisibilityChanged(v, visibilidad);
        if (visibilidad == VISIBLE) invalidate();
    }

    private void renderizar(float salto) {
        Arrays.fill(celdas, ' ');
        Arrays.fill(profundidad, 0f);
        String rampa = RAMPA_ASCII;
        int niveles = rampa.length();
        float cA = (float) Math.cos(angulo), sA = (float) Math.sin(angulo);
        float cB = (float) Math.cos(INCLINACION), sB = (float) Math.sin(INCLINACION);
        float cx = COLUMNAS / 2f, cy = filas / 2f;

        for (int i = 0; i < px.length; i++) {
            // giro sobre el eje vertical, luego inclinacion hacia la camara
            float x1 = px[i] * cA + pz[i] * sA, z1 = -px[i] * sA + pz[i] * cA, y1 = py[i] + salto;
            float y2 = y1 * cB + z1 * sB, z2 = -y1 * sB + z1 * cB;
            float inv = 1f / (z2 + DISTANCIA);
            int col = (int) (cx + escalaX * inv * x1);
            int fila = (int) (cy - escalaY * inv * y2);
            if (col < 0 || col >= COLUMNAS || fila < 0 || fila >= filas) continue;
            int k = fila * COLUMNAS + col;
            if (inv <= profundidad[k]) continue;
            profundidad[k] = inv;

            float nx1 = nx[i] * cA + nz[i] * sA, nz1 = -nx[i] * sA + nz[i] * cA;
            float ny2 = ny[i] * cB + nz1 * sB, nz2 = -ny[i] * sB + nz1 * cB;
            float luz = nx1 * LUZ[0] + ny2 * LUZ[1] + nz2 * LUZ[2];
            celdas[k] = rampa.charAt(luz <= 0 ? 0 : Math.min(niveles - 1, (int) (luz * niveles)));
        }
    }

    // ---------- Geometria ----------

    private static final float PASO = 0.035f;

    /** Perfil lateral (x,y en sentido antihorario) extruido de -medio a +medio en z. */
    private static void prisma(List<float[]> out, float[] perfil, float medio) {
        int n = perfil.length / 2;
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            minX = Math.min(minX, perfil[2 * i]); maxX = Math.max(maxX, perfil[2 * i]);
            minY = Math.min(minY, perfil[2 * i + 1]); maxY = Math.max(maxY, perfil[2 * i + 1]);
        }
        // Costados planos
        for (float x = minX; x <= maxX; x += PASO)
            for (float y = minY; y <= maxY; y += PASO)
                if (dentro(perfil, x, y)) {
                    out.add(new float[]{x, y, -medio, 0, 0, -1});
                    out.add(new float[]{x, y, medio, 0, 0, 1});
                }
        // Contorno (techo, cofre, parabrisas, piso...) con su normal hacia afuera
        for (int i = 0; i < n; i++) {
            float x0 = perfil[2 * i], y0 = perfil[2 * i + 1];
            float x1 = perfil[2 * ((i + 1) % n)], y1 = perfil[2 * ((i + 1) % n) + 1];
            float largo = (float) Math.hypot(x1 - x0, y1 - y0);
            float mx = (y1 - y0) / largo, my = -(x1 - x0) / largo;
            for (float t = 0; t <= largo; t += PASO)
                for (float z = -medio; z <= medio; z += PASO)
                    out.add(new float[]{x0 + (x1 - x0) * t / largo, y0 + (y1 - y0) * t / largo, z, mx, my, 0});
        }
    }

    /** Rueda: cilindro con eje en z. */
    private static void rueda(List<float[]> out, float cx, float cy, float cz, float r, float ancho) {
        for (float a = 0; a < 2 * Math.PI; a += PASO / r) {
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            for (float z = -ancho / 2; z <= ancho / 2; z += PASO)
                out.add(new float[]{cx + r * c, cy + r * s, cz + z, c, s, 0});
            for (float rr = PASO; rr < r; rr += PASO) {
                out.add(new float[]{cx + rr * c, cy + rr * s, cz - ancho / 2, 0, 0, -1});
                out.add(new float[]{cx + rr * c, cy + rr * s, cz + ancho / 2, 0, 0, 1});
            }
        }
    }

    private static boolean dentro(float[] p, float x, float y) {
        boolean d = false;
        for (int i = 0, j = p.length / 2 - 1; i < p.length / 2; j = i++) {
            float xi = p[2 * i], yi = p[2 * i + 1], xj = p[2 * j], yj = p[2 * j + 1];
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) d = !d;
        }
        return d;
    }

    private static float[] normalizar(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / l, y / l, z / l};
    }
}
