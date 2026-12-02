package com.example.carritogalactus;

import static com.example.carritogalactus.Movimiento.*;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MovimientoTest {
    @Test
    public void combinaciones() {
        Movimiento m = new Movimiento();
        assertEquals(ALTO, m.comando());
        m.setAdelante(true);
        assertEquals(ADELANTE, m.comando());
        m.setIzquierda(true);
        assertEquals(ADELANTE_IZQ, m.comando());
        m.setIzquierda(false); m.setDerecha(true);
        assertEquals(ADELANTE_DER, m.comando());
        m.setAtras(true); // pedal + reversa se cancelan -> solo giro
        assertEquals(DERECHA, m.comando());
        m.setAdelante(false);
        assertEquals(ATRAS_DER, m.comando());
        m.setDerecha(false); m.setIzquierda(true);
        assertEquals(ATRAS_IZQ, m.comando());
        m.setAtras(false);
        assertEquals(IZQUIERDA, m.comando());
        m.setDerecha(true);
        assertEquals(ALTO, m.comando());
        m.setAtras(true);
        assertEquals(ATRAS, m.comando());
        m.soltarTodo();
        assertEquals(ALTO, m.comando());
    }
}
