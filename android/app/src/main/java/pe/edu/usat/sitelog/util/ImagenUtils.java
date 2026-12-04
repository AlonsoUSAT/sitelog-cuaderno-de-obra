package pe.edu.usat.sitelog.util;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.WorkerThread;
import androidx.core.content.FileProvider;
import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;

/**
 * Preparación de la evidencia fotográfica (reto R3): se reduce a un máximo de
 * {@link #LADO_MAXIMO_PX} px, se corrige la orientación EXIF y se guarda como JPEG en el
 * almacenamiento privado de la app. El SHA-256 lo calcula el servidor al recibirla.
 */
public final class ImagenUtils {

    public static final int LADO_MAXIMO_PX = 1600;
    public static final int CALIDAD_JPEG = 80;
    private static final String CARPETA_EVIDENCIAS = "evidencias";
    private static final String CARPETA_CAMARA = "camara";

    private ImagenUtils() {
    }

    /** Autoridad del FileProvider declarado en el manifest. */
    @NonNull
    public static String autoridad(@NonNull Context context) {
        return context.getPackageName() + ".fileprovider";
    }

    /** Archivo temporal donde la app de cámara escribe la foto (en caché). */
    @NonNull
    public static Uri crearUriCamara(@NonNull Context context) throws IOException {
        File carpeta = new File(context.getCacheDir(), CARPETA_CAMARA);
        if (!carpeta.exists() && !carpeta.mkdirs()) throw new IOException("No se pudo crear " + carpeta);
        File archivo = File.createTempFile("captura_", ".jpg", carpeta);
        return FileProvider.getUriForFile(context, autoridad(context), archivo);
    }

    /** Carpeta privada con las fotos pendientes de subir (se borra al cerrar sesión). */
    @NonNull
    public static File carpetaEvidencias(@NonNull Context context) {
        return new File(context.getFilesDir(), CARPETA_EVIDENCIAS);
    }

    /**
     * Comprime la imagen de {@code origen} (cámara o galería) y la guarda en la carpeta de
     * evidencias. Debe llamarse fuera del hilo principal.
     *
     * @return el archivo JPEG resultante
     */
    @WorkerThread
    @NonNull
    public static File comprimir(@NonNull Context context, @NonNull Uri origen) throws IOException {
        ContentResolver resolver = context.getContentResolver();

        BitmapFactory.Options limites = new BitmapFactory.Options();
        limites.inJustDecodeBounds = true;
        try (InputStream in = abrir(resolver, origen)) {
            BitmapFactory.decodeStream(in, null, limites);
        }
        if (limites.outWidth <= 0 || limites.outHeight <= 0) {
            throw new IOException("El archivo no es una imagen válida");
        }

        BitmapFactory.Options opciones = new BitmapFactory.Options();
        opciones.inSampleSize = calcularMuestreo(limites.outWidth, limites.outHeight, LADO_MAXIMO_PX);
        Bitmap bitmap;
        try (InputStream in = abrir(resolver, origen)) {
            bitmap = BitmapFactory.decodeStream(in, null, opciones);
        }
        if (bitmap == null) throw new IOException("No se pudo leer la imagen");

        int rotacion;
        try (InputStream in = abrir(resolver, origen)) {
            rotacion = new ExifInterface(in).getRotationDegrees();
        }
        Bitmap ajustado = escalarYRotar(bitmap, LADO_MAXIMO_PX, rotacion);

        File carpeta = carpetaEvidencias(context);
        if (!carpeta.exists() && !carpeta.mkdirs()) throw new IOException("No se pudo crear " + carpeta);
        File destino = new File(carpeta, UUID.randomUUID() + ".jpg");
        try (OutputStream out = new FileOutputStream(destino)) {
            if (!ajustado.compress(Bitmap.CompressFormat.JPEG, CALIDAD_JPEG, out)) {
                throw new IOException("No se pudo comprimir la imagen");
            }
        } finally {
            if (ajustado != bitmap) ajustado.recycle();
            bitmap.recycle();
        }
        return destino;
    }

    /** Mayor potencia de 2 que mantiene el lado mayor en al menos {@code ladoMaximo} px. */
    static int calcularMuestreo(int ancho, int alto, int ladoMaximo) {
        int muestreo = 1;
        int mayor = Math.max(ancho, alto);
        while (mayor / (muestreo * 2) >= ladoMaximo) {
            muestreo *= 2;
        }
        return muestreo;
    }

    /** Dimensiones finales con el lado mayor limitado a {@code ladoMaximo}, sin deformar. */
    static int[] dimensionesFinales(int ancho, int alto, int ladoMaximo) {
        int mayor = Math.max(ancho, alto);
        if (mayor <= ladoMaximo) return new int[]{ancho, alto};
        float escala = (float) ladoMaximo / mayor;
        return new int[]{Math.max(1, Math.round(ancho * escala)), Math.max(1, Math.round(alto * escala))};
    }

    private static Bitmap escalarYRotar(Bitmap original, int ladoMaximo, int rotacion) {
        int[] dim = dimensionesFinales(original.getWidth(), original.getHeight(), ladoMaximo);
        if (rotacion == 0 && dim[0] == original.getWidth() && dim[1] == original.getHeight()) {
            return original;
        }
        Matrix m = new Matrix();
        m.postScale((float) dim[0] / original.getWidth(), (float) dim[1] / original.getHeight());
        if (rotacion != 0) m.postRotate(rotacion);
        return Bitmap.createBitmap(original, 0, 0, original.getWidth(), original.getHeight(), m, true);
    }

    @NonNull
    private static InputStream abrir(ContentResolver resolver, Uri uri) throws IOException {
        InputStream in = resolver.openInputStream(uri);
        if (in == null) throw new IOException("No se pudo abrir " + uri);
        return in;
    }

    /** Elimina todas las fotos locales (cierre de sesión). */
    public static void borrarEvidenciasLocales(@NonNull Context context) {
        borrarRecursivo(carpetaEvidencias(context));
        borrarRecursivo(new File(context.getCacheDir(), CARPETA_CAMARA));
    }

    private static void borrarRecursivo(File f) {
        File[] hijos = f.listFiles();
        if (hijos != null) for (File h : hijos) borrarRecursivo(h);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
