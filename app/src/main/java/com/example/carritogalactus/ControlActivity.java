package com.example.carritogalactus;

import android.annotation.SuppressLint;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.RoundedCorner;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.ImageView;

import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.io.IOException;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Pantalla del controlador: camara de fondo, direccion pulgar izquierdo, pedales pulgar derecho. */
public class ControlActivity extends AppCompatActivity implements ConexionCarrito.Oyente {
    /** El ESP32 frena si no recibe "MoveCar" en 1 s; lo reenviamos con margen. */
    private static final long REENVIO_MS = 250;

    private final Movimiento mov = new Movimiento();
    private final GrabadorVideo grabador = new GrabadorVideo();
    private final Handler principal = new Handler(Looper.getMainLooper());
    /** Sin cuadros en este tiempo = "sin senal" (interferencia encima del ultimo cuadro). */
    private static final long SIN_SENAL_MS = 2000;

    private final Runnable reenvio = new Runnable() {
        @Override public void run() {
            enviarMovimiento();
            boolean sinSenal = SystemClock.uptimeMillis() - ultimoCuadroMs > SIN_SENAL_MS;
            sinVideo.setVisibility(sinSenal ? View.VISIBLE : View.GONE);
            principal.postDelayed(this, REENVIO_MS);
        }
    };
    private ConexionCarrito conexion;

    private ImageView camara;
    private View sinVideo;
    private TextView estado, btnVideo;
    private volatile byte[] ultimoJpeg;
    private volatile Bitmap ultimoFrame;
    private volatile long ultimoCuadroMs = -SIN_SENAL_MS;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_control);
        // Pantalla completa (sin barras que se abran por accidente) y siempre encendida mientras manejas.
        WindowInsetsControllerCompat barras = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        barras.hide(WindowInsetsCompat.Type.systemBars());
        barras.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            ajustarAPantalla(v, insets);
            return insets;
        });

        conexion = new ConexionCarrito(this, this);
        camara = findViewById(R.id.camara);
        estado = findViewById(R.id.estado);
        sinVideo = findViewById(R.id.sinVideo);
        btnVideo = findViewById(R.id.btnVideo);

        Map<View, Consumer<Boolean>> direccion = new LinkedHashMap<>();
        direccion.put(findViewById(R.id.btnIzquierda), mov::setIzquierda);
        direccion.put(findViewById(R.id.btnDerecha), mov::setDerecha);
        zonaManejo(findViewById(R.id.zonaDireccion), direccion);

        Map<View, Consumer<Boolean>> pedales = new LinkedHashMap<>();
        pedales.put(findViewById(R.id.btnReversa), mov::setAtras);
        pedales.put(findViewById(R.id.btnPedal), mov::setAdelante);
        zonaManejo(findViewById(R.id.zonaPedales), pedales);

        findViewById(R.id.btnFoto).setOnClickListener(v -> foto());
        btnVideo.setOnClickListener(v -> video());
    }

    @Override
    protected void onResume() {
        super.onResume();
        mostrarEstado(false, true);
        conexion.conectar(ip());
        principal.post(reenvio);
    }

    @Override
    protected void onPause() {
        super.onPause();
        principal.removeCallbacks(reenvio);
        mov.soltarTodo();
        enviarMovimiento();
        conexion.cerrar(); // el ESP32 tambien frena al desconectarse
        if (grabador.grabando()) video();
    }

    private String ip() { return ConexionCarrito.ipGuardada(this); }

    private void enviarMovimiento() { conexion.enviar("MoveCar", mov.comando()); }

    /**
     * Evita que la camara frontal y las esquinas redondas de la pantalla corten el marco y los botones:
     * el marco se separa de la camara y redondea sus esquinas siguiendo la curva de la pantalla.
     */
    private void ajustarAPantalla(View controles, WindowInsetsCompat insets) {
        Insets b = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
        int esquina = radioEsquinaPantalla(insets);
        int margen = dp(8);

        View marco = findViewById(R.id.marco);
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) marco.getLayoutParams();
        lp.setMargins(b.left + margen, b.top + margen, b.right + margen, b.bottom + margen);
        marco.setLayoutParams(lp);
        // Mismo centro que la curva de la pantalla: el borde se ve completo en las esquinas
        ((GradientDrawable) marco.getBackground().mutate()).setCornerRadius(Math.max(dp(6), esquina - margen));

        View etiqueta = findViewById(R.id.etiquetaCam);
        ViewGroup.MarginLayoutParams le = (ViewGroup.MarginLayoutParams) etiqueta.getLayoutParams();
        le.bottomMargin = b.bottom + margen - dp(8); // centrada sobre la linea inferior
        etiqueta.setLayoutParams(le);

        // Los botones de las esquinas quedan dentro de la curva del marco
        int p = margen + dp(6) + esquina * 3 / 10;
        controles.setPadding(b.left + p, b.top + p, b.right + p, b.bottom + p);
    }

    private static int radioEsquinaPantalla(WindowInsetsCompat insets) {
        if (Build.VERSION.SDK_INT < 31) return 0;
        WindowInsets wi = insets.toWindowInsets();
        if (wi == null) return 0;
        int r = 0;
        for (int pos : new int[]{RoundedCorner.POSITION_TOP_LEFT, RoundedCorner.POSITION_TOP_RIGHT,
                RoundedCorner.POSITION_BOTTOM_LEFT, RoundedCorner.POSITION_BOTTOM_RIGHT}) {
            RoundedCorner c = wi.getRoundedCorner(pos);
            if (c != null) r = Math.max(r, c.getRadius());
        }
        return r;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void mostrarEstado(boolean conectado, boolean intentando) {
        estado.setText(conectado ? "[ CONECTADO ]" : intentando ? "[ CONECTANDO… ]" : "[ SIN CONEXIÓN ]");
        estado.setTextColor(getColor(conectado ? R.color.verde
                : intentando ? R.color.ambar_tenue : R.color.rojo_tenue));
    }

    // ---------- Eventos de la conexion (hilo de OkHttp) ----------

    @Override
    public void alCambiarEstado(boolean conectado) {
        if (conectado) enviarMovimiento(); // al (re)conectar, el ESP32 no recuerda nada
        runOnUiThread(() -> mostrarEstado(conectado, false));
    }

    @Override
    public void alRecibirCuadro(byte[] jpg) {
        Bitmap bmp = BitmapFactory.decodeByteArray(jpg, 0, jpg.length);
        if (bmp == null) return;
        ultimoJpeg = jpg;
        ultimoFrame = bmp;
        ultimoCuadroMs = SystemClock.uptimeMillis();
        grabador.frame(bmp);
        runOnUiThread(() -> camara.setImageBitmap(bmp));
    }

    // ---------- Controles de manejo ----------

    /**
     * Zona de manejo para un pulgar: mientras el dedo este en la zona se activa el boton MAS CERCANO,
     * asi puedes deslizar de izquierda a derecha (o de pedal a reversa) sin levantar el dedo,
     * y un toque que cae un poco fuera del boton sigue contando. Soltar = alto.
     * Cada zona recibe su propio dedo (multitouch).
     */
    @SuppressLint("ClickableViewAccessibility")
    private void zonaManejo(ViewGroup zona, Map<View, Consumer<Boolean>> botones) {
        zona.setOnTouchListener((z, e) -> {
            int accion = e.getActionMasked();
            View activo = accion == MotionEvent.ACTION_UP || accion == MotionEvent.ACTION_CANCEL
                    ? null : masCercano(botones.keySet(), e.getX(), e.getY());
            boolean cambio = false;
            for (Map.Entry<View, Consumer<Boolean>> b : botones.entrySet()) {
                View v = b.getKey();
                boolean on = v == activo;
                if (v.isPressed() == on) continue;
                v.setPressed(on);
                b.getValue().accept(on);
                cambio = true;
                if (on) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); // se siente sin mirar
            }
            if (cambio) enviarMovimiento(); // al instante, sin esperar el reenvio
            return true;
        });
        // Que el gesto "atras" del borde de la pantalla no robe el toque de los controles.
        zona.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                v.setSystemGestureExclusionRects(List.of(new Rect(0, 0, r - l, b - t))));
    }

    private static View masCercano(Iterable<View> vistas, float x, float y) {
        View mejor = null;
        float min = Float.MAX_VALUE;
        for (View v : vistas) {
            float dx = v.getX() + v.getWidth() / 2f - x;
            float dy = v.getY() + v.getHeight() / 2f - y;
            float d = dx * dx + dy * dy;
            if (d < min) {
                min = d;
                mejor = v;
            }
        }
        return mejor;
    }

    // ---------- Foto / Video ----------

    private void foto() {
        byte[] jpg = ultimoJpeg;
        if (jpg == null) {
            toast("Sin video");
            return;
        }
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, "ElComal_" + System.currentTimeMillis() + ".jpg");
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ElComal");
        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        try (OutputStream o = uri == null ? null : getContentResolver().openOutputStream(uri)) {
            if (o == null) throw new IOException();
            o.write(jpg);
            toast("Foto guardada en Galería");
        } catch (IOException e) {
            toast("No se pudo guardar la foto");
        }
    }

    private void video() {
        if (grabador.grabando()) {
            boolean ok = grabador.detener(getContentResolver());
            btnVideo.setText("VIDEO");
            toast(ok ? "Video guardado en Galería" : "Video vacío, descartado");
            return;
        }
        Bitmap f = ultimoFrame;
        if (f == null) {
            toast("Sin video");
            return;
        }
        try {
            grabador.iniciar(this, f.getWidth(), f.getHeight());
            btnVideo.setText("● REC");
        } catch (IOException | RuntimeException e) {
            toast("No se pudo grabar");
        }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
