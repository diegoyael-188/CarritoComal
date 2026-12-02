package com.example.carritogalactus;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

/** Dos dedos: Acelerador (pulgar derecho) + Izquierda (pulgar izquierdo) a la vez = diagonal. */
@RunWith(AndroidJUnit4.class)
public class DiagonalTest {
    @Test
    public void aceleradorMasIzquierdaAlMismoTiempo() {
        try (ActivityScenario<ControlActivity> s = ActivityScenario.launch(ControlActivity.class)) {
            Instrumentation inst = InstrumentationRegistry.getInstrumentation();
            inst.waitForIdleSync();
            View[] v = new View[2];
            s.onActivity(a -> {
                v[0] = a.findViewById(R.id.btnPedal);
                v[1] = a.findViewById(R.id.btnIzquierda);
            });
            float[] p0 = centro(v[0]), p1 = centro(v[1]);
            long t = SystemClock.uptimeMillis();

            inst.sendPointerSync(evento(t, MotionEvent.ACTION_DOWN, p0));
            inst.sendPointerSync(evento(t, MotionEvent.ACTION_POINTER_DOWN
                    | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), p0, p1));
            inst.waitForIdleSync();
            assertTrue("Acelerador presionado", v[0].isPressed());
            assertTrue("Izquierda presionada", v[1].isPressed());

            inst.sendPointerSync(evento(t, MotionEvent.ACTION_POINTER_UP
                    | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), p0, p1));
            inst.sendPointerSync(evento(t, MotionEvent.ACTION_UP, p0));
            inst.waitForIdleSync();
            assertFalse(v[0].isPressed());
            assertFalse(v[1].isPressed());
        }
    }

    private static float[] centro(View v) {
        int[] xy = new int[2];
        v.getLocationOnScreen(xy);
        return new float[]{xy[0] + v.getWidth() / 2f, xy[1] + v.getHeight() / 2f};
    }

    private static MotionEvent evento(long inicio, int accion, float[]... dedos) {
        int n = dedos.length;
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            props[i] = new MotionEvent.PointerProperties();
            props[i].id = i;
            props[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = dedos[i][0];
            coords[i].y = dedos[i][1];
            coords[i].pressure = 1;
            coords[i].size = 1;
        }
        return MotionEvent.obtain(inicio, SystemClock.uptimeMillis(), accion, n, props, coords,
                0, 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
    }
}
