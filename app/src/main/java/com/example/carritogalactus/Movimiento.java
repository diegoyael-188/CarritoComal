package com.example.carritogalactus;

/**
 * Traduce el estado de los botones (pedal, reversa, flechas) al valor de "MoveCar"
 * que entiende el ESP32. Carrito diferencial: 2 motores + rueda loca.
 */
public class Movimiento {
    public static final int ALTO = 0, ADELANTE = 1, ATRAS = 2, IZQUIERDA = 3, DERECHA = 4,
            ADELANTE_IZQ = 5, ADELANTE_DER = 6, ATRAS_IZQ = 7, ATRAS_DER = 8;

    private volatile boolean adelante, atras, izquierda, derecha;

    public void setAdelante(boolean v) { adelante = v; }
    public void setAtras(boolean v) { atras = v; }
    public void setIzquierda(boolean v) { izquierda = v; }
    public void setDerecha(boolean v) { derecha = v; }

    public void soltarTodo() { adelante = atras = izquierda = derecha = false; }

    public int comando() {
        // Botones opuestos presionados a la vez se cancelan.
        int avance = (adelante ? 1 : 0) - (atras ? 1 : 0);
        int giro = (derecha ? 1 : 0) - (izquierda ? 1 : 0);
        if (avance > 0) return giro < 0 ? ADELANTE_IZQ : giro > 0 ? ADELANTE_DER : ADELANTE;
        if (avance < 0) return giro < 0 ? ATRAS_IZQ : giro > 0 ? ATRAS_DER : ATRAS;
        return giro < 0 ? IZQUIERDA : giro > 0 ? DERECHA : ALTO;
    }
}
