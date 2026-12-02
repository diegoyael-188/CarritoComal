package com.example.carritogalactus;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.view.Surface;

import java.io.IOException;

/** Graba los cuadros del stream a un MP4 en Galeria (Movies/ElComal). */
public class GrabadorVideo {
    private MediaRecorder rec;
    private Surface superficie;
    private ParcelFileDescriptor archivo;
    private Uri uri;

    public synchronized boolean grabando() { return rec != null; }

    @SuppressWarnings("deprecation") // new MediaRecorder() para API 29-30
    public synchronized void iniciar(Context ctx, int ancho, int alto) throws IOException {
        ContentResolver cr = ctx.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.Video.Media.DISPLAY_NAME, "ElComal_" + System.currentTimeMillis() + ".mp4");
        v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        v.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/ElComal");
        v.put(MediaStore.Video.Media.IS_PENDING, 1);
        uri = cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IOException("MediaStore");
        archivo = cr.openFileDescriptor(uri, "w");

        MediaRecorder r = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(ctx) : new MediaRecorder();
        r.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        r.setOutputFile(archivo.getFileDescriptor());
        r.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        r.setVideoSize(ancho & ~1, alto & ~1); // el codificador exige medidas pares
        r.setVideoFrameRate(15);
        r.setVideoEncodingBitRate(2_000_000);
        try {
            r.prepare();
            r.start();
        } catch (IOException | RuntimeException e) {
            r.release();
            limpiar(cr, false);
            throw e;
        }
        rec = r;
        superficie = r.getSurface();
    }

    /** Llamado desde el hilo del stream. */
    public synchronized void frame(Bitmap bmp) {
        if (rec == null) return;
        Canvas c = superficie.lockHardwareCanvas();
        c.drawBitmap(bmp, 0, 0, null);
        superficie.unlockCanvasAndPost(c);
    }

    /** @return true si el video quedo guardado. */
    public synchronized boolean detener(ContentResolver cr) {
        if (rec == null) return false;
        boolean ok = true;
        try {
            rec.stop();
        } catch (RuntimeException e) {
            ok = false; // stop() falla si no llego ningun cuadro
        }
        rec.release();
        rec = null;
        limpiar(cr, ok);
        return ok;
    }

    private void limpiar(ContentResolver cr, boolean guardar) {
        try { if (archivo != null) archivo.close(); } catch (IOException ignored) { }
        archivo = null;
        if (uri == null) return;
        if (guardar) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Video.Media.IS_PENDING, 0);
            cr.update(uri, v, null, null);
        } else {
            cr.delete(uri, null, null);
        }
        uri = null;
    }
}
