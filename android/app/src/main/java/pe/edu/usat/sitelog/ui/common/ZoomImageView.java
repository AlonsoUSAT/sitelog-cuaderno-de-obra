package pe.edu.usat.sitelog.ui.common;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageView;

/**
 * ImageView con zoom para ver una foto de evidencia: empieza ajustada a la pantalla, se acerca
 * pellizcando (hasta 5x) o con doble toque, y se arrastra cuando está ampliada.
 * Sin bibliotecas externas: una {@link Matrix} que se escala y se traslada.
 */
public class ZoomImageView extends AppCompatImageView {

    private static final float ZOOM_MAXIMO = 5f;
    private static final float ZOOM_DOBLE_TOQUE = 2.5f;

    @Nullable private Matrix matriz;
    private final float[] valores = new float[9];
    private float escalaAjustada = 1f;
    private ScaleGestureDetector pellizco;
    private GestureDetector gestos;

    public ZoomImageView(@NonNull Context context) {
        this(context, null);
    }

    public ZoomImageView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        matriz = new Matrix();
        setScaleType(ScaleType.MATRIX);
        pellizco = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(@NonNull ScaleGestureDetector d) {
                escalar(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                return true;
            }
        });
        gestos = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(@NonNull MotionEvent e) {
                return true;
            }

            @Override
            public boolean onScroll(@Nullable MotionEvent e1, @NonNull MotionEvent e2, float dx, float dy) {
                if (!estaAmpliada()) return false;
                matriz.postTranslate(-dx, -dy);
                aplicar();
                return true;
            }

            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                if (estaAmpliada()) ajustar();
                else escalar(ZOOM_DOBLE_TOQUE, e.getX(), e.getY());
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(@NonNull MotionEvent e) {
                return performClick();
            }
        });
    }

    @Override
    public void setImageDrawable(@Nullable Drawable drawable) {
        super.setImageDrawable(drawable);
        ajustar();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        ajustar();
    }

    @SuppressLint("ClickableViewAccessibility") // el toque simple llama a performClick()
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (pellizco == null || gestos == null) return super.onTouchEvent(event);
        pellizco.onTouchEvent(event);
        gestos.onTouchEvent(event);
        // Mientras está ampliada, el arrastre es de la foto y no del contenedor.
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(estaAmpliada());
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    /** Vuelve a la foto completa, centrada y ajustada a la vista. */
    public void ajustar() {
        Drawable d = getDrawable();
        if (matriz == null || d == null || getWidth() == 0 || getHeight() == 0) return;
        float dw = d.getIntrinsicWidth();
        float dh = d.getIntrinsicHeight();
        if (dw <= 0 || dh <= 0) return;
        escalaAjustada = Math.min(getWidth() / dw, getHeight() / dh);
        matriz.reset();
        matriz.postScale(escalaAjustada, escalaAjustada);
        matriz.postTranslate((getWidth() - dw * escalaAjustada) / 2f, (getHeight() - dh * escalaAjustada) / 2f);
        setImageMatrix(matriz);
    }

    public boolean estaAmpliada() {
        return escalaActual() > escalaAjustada * 1.01f;
    }

    private float escalaActual() {
        if (matriz == null) return 1f;
        matriz.getValues(valores);
        return valores[Matrix.MSCALE_X];
    }

    private void escalar(float factor, float x, float y) {
        if (matriz == null || getDrawable() == null) return;
        float actual = escalaActual();
        float nueva = Math.max(escalaAjustada, Math.min(actual * factor, escalaAjustada * ZOOM_MAXIMO));
        float f = nueva / actual;
        matriz.postScale(f, f, x, y);
        aplicar();
    }

    /** Evita bordes vacíos: centra lo que es más chico que la vista y no deja salir lo ampliado. */
    private void aplicar() {
        Drawable d = getDrawable();
        if (matriz == null || d == null) return;
        RectF r = new RectF(0, 0, d.getIntrinsicWidth(), d.getIntrinsicHeight());
        matriz.mapRect(r);
        float dx = 0;
        float dy = 0;
        if (r.width() <= getWidth()) dx = (getWidth() - r.width()) / 2f - r.left;
        else if (r.left > 0) dx = -r.left;
        else if (r.right < getWidth()) dx = getWidth() - r.right;
        if (r.height() <= getHeight()) dy = (getHeight() - r.height()) / 2f - r.top;
        else if (r.top > 0) dy = -r.top;
        else if (r.bottom < getHeight()) dy = getHeight() - r.bottom;
        matriz.postTranslate(dx, dy);
        setImageMatrix(matriz);
    }
}
