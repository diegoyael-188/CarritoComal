package com.example.carritogalactus;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Inicio estilo consola. Se conecta al carrito solo para mostrar el estado real del enlace
 * (vehiculo = canal de control, camara = llegan cuadros) y lo refleja en el carro ASCII y con toasts.
 */
public class MainActivity extends AppCompatActivity implements ConexionCarrito.Oyente {
    private static final long CAMARA_VIVA_MS = 2000;

    private final Handler principal = new Handler(Looper.getMainLooper());
    private final Runnable revisarCamara = new Runnable() {
        @Override public void run() {
            mostrarCamara(SystemClock.uptimeMillis() - ultimoCuadroMs < CAMARA_VIVA_MS);
            principal.postDelayed(this, 500);
        }
    };

    private ConexionCarrito conexion;
    private CarroAscii carro;
    private TextView valVehiculo, valCamara, valIp, lineaEstado;
    private Boolean vehiculo;                 // null = buscando; evita repetir toasts en cada reintento
    private boolean camara;
    private volatile long ultimoCuadroMs = -CAMARA_VIVA_MS;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(false);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets b = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(b.left, b.top, b.right, b.bottom);
            return insets;
        });

        conexion = new ConexionCarrito(this, this);
        carro = findViewById(R.id.carro);
        valVehiculo = findViewById(R.id.valVehiculo);
        valCamara = findViewById(R.id.valCamara);
        valIp = findViewById(R.id.valIp);
        lineaEstado = findViewById(R.id.lineaEstado);

        findViewById(R.id.btnVamos).setOnClickListener(v ->
                startActivity(new Intent(this, ControlActivity.class)));
        findViewById(R.id.btnReintentar).setOnClickListener(v -> {
            toast("Reintentando conexión…");
            conectar();
        });
        findViewById(R.id.btnCopiar).setOnClickListener(v -> copiarEstado());
    }

    @Override
    protected void onResume() {
        super.onResume();
        conectar();
        principal.post(revisarCamara);
    }

    @Override
    protected void onPause() {
        super.onPause();
        principal.removeCallbacks(revisarCamara);
        conexion.cerrar(); // el controlador abre su propia conexion
    }

    private void conectar() {
        vehiculo = null;
        mostrarVehiculo();
        valIp.setText(ConexionCarrito.ipGuardada(this));
        conexion.conectar(ConexionCarrito.ipGuardada(this));
    }

    // ---------- Eventos de la conexion (hilo de OkHttp) ----------

    @Override
    public void alCambiarEstado(boolean conectado) {
        runOnUiThread(() -> {
            if (vehiculo != null && vehiculo == conectado) return; // los reintentos no repiten toast
            vehiculo = conectado;
            mostrarVehiculo();
            toast(conectado ? "Vehículo conectado" : "No se pudo conectar con el carrito");
        });
    }

    @Override
    public void alRecibirCuadro(byte[] jpg) {
        ultimoCuadroMs = SystemClock.uptimeMillis(); // aqui solo importa que la camara responde
    }

    // ---------- Vista ----------

    private void mostrarVehiculo() {
        boolean ok = Boolean.TRUE.equals(vehiculo);
        carro.setConectado(ok);
        if (vehiculo == null) {
            valVehiculo.setText("[ BUSCANDO… ]");
            valVehiculo.setTextColor(getColor(R.color.ambar_tenue));
            lineaEstado.setText("> buscando a EL COMAL…");
        } else {
            valVehiculo.setText(ok ? "[ CONECTADO ]" : "[ SIN ENLACE ]");
            valVehiculo.setTextColor(getColor(ok ? R.color.verde : R.color.rojo_tenue));
            lineaEstado.setText(ok ? "> enlace establecido con EL COMAL" : "> sin enlace · reintentando cada 2 s");
        }
        lineaEstado.setTextColor(getColor(ok ? R.color.verde : R.color.rojo_tenue));
    }

    private void mostrarCamara(boolean viva) {
        if (viva == camara && valCamara.getTag() != null) return;
        camara = viva;
        valCamara.setTag(true);
        valCamara.setText(viva ? "[ EN LÍNEA ]" : "[ SIN SEÑAL ]");
        valCamara.setTextColor(getColor(viva ? R.color.verde : R.color.rojo_tenue));
    }

    private void copiarEstado() {
        String estado = "EL COMAL | vehículo: " + valVehiculo.getText() + " | cámara: " + valCamara.getText()
                + " | ip: " + valIp.getText();
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Estado EL COMAL", estado));
        toast("Estado copiado");
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
