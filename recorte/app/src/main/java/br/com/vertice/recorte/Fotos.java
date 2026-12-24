package br.com.vertice.recorte;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.Consumer;

/** Copia um pedaço da tela e salva na galeria, na pasta Referencias. */
final class Fotos {
    private Fotos() { }

    /** Copia a área (em pixels da view). Entrega null se o Android não deixar. */
    static void copiar(Window janela, View v, Rect area, Handler h, Consumer<Bitmap> pronto) {
        int[] xy = new int[2];
        v.getLocationInWindow(xy);
        Rect r = new Rect(area);
        r.offset(xy[0], xy[1]);
        try {
            Bitmap b = Bitmap.createBitmap(area.width(), area.height(), Bitmap.Config.ARGB_8888);
            PixelCopy.request(janela, r, b, cod -> pronto.accept(cod == PixelCopy.SUCCESS ? b : null), h);
        } catch (IllegalArgumentException | OutOfMemoryError e) { pronto.accept(null); }
    }

    static String nome(String dominio, String tipo) {
        return dominio + "_" + tipo + "_" + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date());
    }

    /** Fora da tela principal, para não travar. Entrega null se não conseguir gravar. */
    static void salvar(Context c, Bitmap b, String nome, boolean jpeg, Handler h, Consumer<Uri> pronto) {
        new Thread(() -> { Uri u = gravar(c.getContentResolver(), b, nome, jpeg); h.post(() -> pronto.accept(u)); }).start();
    }

    private static Uri gravar(ContentResolver cr, Bitmap b, String nome, boolean jpeg) {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, nome + (jpeg ? ".jpg" : ".png"));
        v.put(MediaStore.Images.Media.MIME_TYPE, jpeg ? "image/jpeg" : "image/png");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Referencias");
        v.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri u = null;
        try {
            u = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (u == null) return null;
            boolean ok;
            try (OutputStream o = cr.openOutputStream(u)) {
                ok = o != null && b.compress(jpeg ? Bitmap.CompressFormat.JPEG : Bitmap.CompressFormat.PNG, 94, o);
            }
            if (!ok) throw new IOException("não gravou");
            v.clear();
            v.put(MediaStore.Images.Media.IS_PENDING, 0);
            cr.update(u, v, null, null);
            return u;
        } catch (Exception e) {
            if (u != null) cr.delete(u, null, null);
            return null;
        }
    }
}
