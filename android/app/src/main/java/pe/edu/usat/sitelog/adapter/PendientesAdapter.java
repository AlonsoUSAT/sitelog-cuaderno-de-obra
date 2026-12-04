package pe.edu.usat.sitelog.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.local.relation.PendienteConObra;
import pe.edu.usat.sitelog.databinding.ItemAsientoBinding;
import pe.edu.usat.sitelog.domain.ClasificadorPendientes;

/**
 * Lista de «Pendientes»: títulos de sección y, debajo, las mismas tarjetas de asiento de la
 * lista de la obra (se reutiliza {@link AsientoAdapter.AsientoViewHolder}). Solo presentación.
 */
public class PendientesAdapter extends ListAdapter<PendientesAdapter.Fila, RecyclerView.ViewHolder> {

    public interface OnPendienteClickListener {
        void onPendienteClick(@NonNull PendienteConObra asiento);
    }

    /** Una fila: o es un título de sección o es un asiento. */
    public static final class Fila {
        @Nullable final ClasificadorPendientes.Seccion seccion;
        final int cantidad;
        @Nullable final PendienteConObra asiento;

        private Fila(@Nullable ClasificadorPendientes.Seccion seccion, int cantidad,
                     @Nullable PendienteConObra asiento) {
            this.seccion = seccion;
            this.cantidad = cantidad;
            this.asiento = asiento;
        }

        boolean esEncabezado() {
            return asiento == null;
        }
    }

    private static final int TIPO_ENCABEZADO = 0;
    private static final int TIPO_ASIENTO = 1;

    private final OnPendienteClickListener listener;

    public PendientesAdapter(@NonNull OnPendienteClickListener listener) {
        super(DIFF);
        this.listener = listener;
    }

    /** Convierte los grupos del clasificador en filas (título + asientos). */
    public void enviarGrupos(@NonNull List<ClasificadorPendientes.Grupo> grupos) {
        List<Fila> filas = new ArrayList<>();
        for (ClasificadorPendientes.Grupo g : grupos) {
            filas.add(new Fila(g.seccion, g.asientos.size(), null));
            for (PendienteConObra p : g.asientos) filas.add(new Fila(g.seccion, 0, p));
        }
        submitList(filas);
    }

    @Override
    public int getItemViewType(int position) {
        return getItem(position).esEncabezado() ? TIPO_ENCABEZADO : TIPO_ASIENTO;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TIPO_ENCABEZADO) {
            return new EncabezadoViewHolder(inflater.inflate(R.layout.item_pendientes_encabezado, parent, false));
        }
        return new AsientoAdapter.AsientoViewHolder(ItemAsientoBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Fila fila = getItem(position);
        if (holder instanceof EncabezadoViewHolder && fila.seccion != null) {
            TextView tv = (TextView) holder.itemView;
            tv.setText(tv.getContext().getString(fila.seccion.titulo) + " · " + fila.cantidad);
        } else if (holder instanceof AsientoAdapter.AsientoViewHolder && fila.asiento != null) {
            PendienteConObra p = fila.asiento;
            AsientoAdapter.AsientoViewHolder vh = (AsientoAdapter.AsientoViewHolder) holder;
            vh.bind(p, a -> listener.onPendienteClick(p));
            vh.mostrarObra(p.codigoObra, p.asiento.getFrenteNombre());
        }
    }

    static final class EncabezadoViewHolder extends RecyclerView.ViewHolder {
        EncabezadoViewHolder(@NonNull android.view.View itemView) {
            super(itemView);
        }
    }

    private static final DiffUtil.ItemCallback<Fila> DIFF = new DiffUtil.ItemCallback<Fila>() {
        @Override
        public boolean areItemsTheSame(@NonNull Fila a, @NonNull Fila b) {
            if (a.esEncabezado() || b.esEncabezado()) {
                return a.esEncabezado() && b.esEncabezado() && java.util.Objects.equals(a.seccion, b.seccion);
            }
            return a.asiento.asiento.getLocalId() == b.asiento.asiento.getLocalId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull Fila a, @NonNull Fila b) {
            if (a.esEncabezado()) return a.cantidad == b.cantidad;
            return java.util.Objects.equals(a.seccion, b.seccion)
                    && Objects.equals(a.asiento.codigoObra, b.asiento.codigoObra)
                    && a.asiento.asiento.getEstado().equals(b.asiento.asiento.getEstado())
                    && Objects.equals(a.asiento.asiento.getNumeroCorrelativo(), b.asiento.asiento.getNumeroCorrelativo())
                    && Objects.equals(a.asiento.asiento.getFechaLimiteAbsolucion(), b.asiento.asiento.getFechaLimiteAbsolucion())
                    && a.asiento.asiento.getTitulo().equals(b.asiento.asiento.getTitulo());
        }
    };
}
