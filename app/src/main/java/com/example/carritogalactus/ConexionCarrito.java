package com.example.carritogalactus;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

/**
 * Conexion Wi-Fi con el ESP32 por dos WebSocket, igual que su pagina web:
 * /CarInput (texto "clave,valor") y /Camera (cada cuadro JPEG en binario).
 * Si se cae, reintenta cada 2 s.
 */
public class ConexionCarrito {
    public interface Oyente {
        void alCambiarEstado(boolean conectado); // hilo de OkHttp
        void alRecibirCuadro(byte[] jpg);        // hilo de OkHttp
    }

    private final Context ctx;
    private final Oyente oyente;
    private final Handler reintento = new Handler(Looper.getMainLooper());
    private OkHttpClient cliente;
    private Network redCliente;
    private volatile String ip;          // null = cerrado
    private volatile WebSocket control, camara;
    private volatile boolean conectado;
    private volatile int generacion;

    /** IP del carrito guardada en Configuracion (la comparten inicio y controlador). */
    public static String ipGuardada(Context c) {
        return c.getSharedPreferences("config", Context.MODE_PRIVATE).getString("ip", "192.168.4.1");
    }

    public ConexionCarrito(Context ctx, Oyente oyente) {
        this.ctx = ctx.getApplicationContext();
        this.oyente = oyente;
    }

    public void conectar(String ip) {
        cerrar();
        this.ip = ip;
        control = abrir("/CarInput");
        camara = abrir("/Camera");
    }

    public void cerrar() {
        generacion++; // solo se llama desde el hilo principal
        ip = null;
        reintento.removeCallbacksAndMessages(null);
        WebSocket c = control, v = camara;
        control = camara = null;
        if (c != null) c.close(1000, null);
        if (v != null) v.close(1000, null);
        conectado = false;
    }

    public boolean conectado() { return conectado; }

    /** Envia "clave,valor" si el canal de control esta abierto. */
    public void enviar(String clave, int valor) {
        WebSocket w = control;
        if (conectado && w != null) w.send(clave + "," + valor);
    }

    private WebSocket abrir(String ruta) {
        String destino = ip;
        if (destino == null) return null;
        int gen = generacion; // los eventos de sockets de una conexion anterior se ignoran
        boolean esControl = ruta.equals("/CarInput");
        Request req = new Request.Builder().url("ws://" + destino + ruta).build();
        return cliente().newWebSocket(req, new WebSocketListener() {
            @Override public void onOpen(WebSocket w, Response r) {
                if (gen != generacion || !esControl) return;
                conectado = true;
                oyente.alCambiarEstado(true);
            }
            @Override public void onMessage(WebSocket w, ByteString bytes) {
                if (gen == generacion && !esControl) oyente.alRecibirCuadro(bytes.toByteArray());
            }
            @Override public void onClosing(WebSocket w, int code, String reason) { w.close(1000, null); }
            @Override public void onClosed(WebSocket w, int code, String reason) { caido(gen, esControl, ruta); }
            @Override public void onFailure(WebSocket w, Throwable t, Response r) {
                Log.w("ConexionCarrito", "Fallo " + ruta + ": " + t); // ver con Logcat si no conecta
                caido(gen, esControl, ruta);
            }
        });
    }

    private void caido(int gen, boolean esControl, String ruta) {
        if (gen != generacion) return;
        if (esControl) {
            conectado = false;
            oyente.alCambiarEstado(false);
        }
        reintento.postDelayed(() -> {
            if (gen != generacion) return;
            WebSocket nuevo = abrir(ruta);
            if (esControl) control = nuevo; else camara = nuevo;
        }, 2000);
    }

    /**
     * La red del carrito no tiene internet: Android manda el trafico por datos moviles
     * y 192.168.4.1 no responde. Los sockets se abren sobre la red Wi-Fi si existe.
     */
    private synchronized OkHttpClient cliente() {
        Network wifi = redWifi();
        if (cliente == null || !Objects.equals(wifi, redCliente)) {
            OkHttpClient.Builder b = new OkHttpClient.Builder()
                    .connectTimeout(3, TimeUnit.SECONDS)
                    .pingInterval(3, TimeUnit.SECONDS); // detecta si el carrito desaparece
            if (wifi != null) b.socketFactory(wifi.getSocketFactory());
            cliente = b.build();
            redCliente = wifi;
        }
        return cliente;
    }

    @SuppressWarnings("deprecation") // getAllNetworks: alternativa con callbacks no vale la pena aqui
    private Network redWifi() {
        ConnectivityManager cm = ctx.getSystemService(ConnectivityManager.class);
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities cap = cm.getNetworkCapabilities(n);
            if (cap != null && cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return n;
        }
        return null;
    }
}
