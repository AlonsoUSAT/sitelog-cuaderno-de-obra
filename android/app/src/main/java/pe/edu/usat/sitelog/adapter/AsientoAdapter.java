package pe.edu.usat.sitelog.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Objects;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.local.relation.AsientoConEnvio;
import pe.edu.usat.sitelog.databinding.ItemAsientoBinding;
import pe.edu.usat.sitelog.domain.ReglasAsiento;
import pe.edu.usat.sitelog.data.model.EstadoSync;
import pe.edu.usat.sitelog.ui.common.AsientoUi;
import pe.edu.usat.sitelog.util.FechaUtils;

/** Tarjetas de la lista cronológica de asientos. Solo presentación. */
public class AsientoAdapter extends ListAdapter<AsientoConEnvio, AsientoAdapter.AsientoViewHolder> {

    public interface OnAsientoClickListener {
        void onAsientoClick(@NonNull AsientoConEnvio asiento);
    }

    private final OnAsientoClickListener listener;
    /** Código de la obra que se muestra en cada tarjeta (Módulo 2). */
    @Nullable
    private final String codigoObra;

    public AsientoAdapter(@NonNull OnAsientoClickListener listener) {
        this(listener, null);
    }

    public AsientoAdapter(@NonNull OnAsientoClickListener listener, @Nullable String codigoObra) {
        super(DIFF);
        this.listener = listener;
        this.codigoObra = codigoObra;
    }

    @NonNull
    @Override
    public AsientoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new AsientoViewHolder(ItemAsientoBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull AsientoViewHolder holder, int position) {
        holder.bind(getItem(position), listener);
        if (codigoObra != null && !codigoObra.isEmpty()) {
            holder.mostrarObra(codigoObra, getItem(position).asiento.getFrenteNombre());
        }
    }

    static final class AsientoViewHolder extends RecyclerView.ViewHolder {

        private final ItemAsientoBinding b;

        AsientoViewHolder(@NonNull ItemAsientoBinding binding) {
            super(binding.getRoot());
            this.b = binding;
        }

        void bind(@NonNull AsientoConEnvio item, @NonNull OnAsientoClickListener listener) {
            Context ctx = itemView.getContext();
            AsientoEntity a = item.asiento;

            b.tvNumero.setText(AsientoUi.numero(ctx, a.getNumeroCorrelativo()));
            b.tvTipo.setText(AsientoUi.tipo(ctx, a.getTipo()));
            AsientoUi.pintarEstado(b.chipEstado, a.getEstado());
            b.tvTitulo.setText(a.getTitulo().isEmpty() ? ctx.getString(R.string.asiento_sin_titulo) : a.getTitulo());

            String autor = a.getUsuarioNombre() != null ? a.getUsuarioNombre() : ctx.getString(R.string.asiento_autor_yo);
            b.tvMeta.setText(ctx.getString(R.string.asiento_meta,
                    FechaUtils.formatoFechaHora(AsientoUi.fechaReferencia(a)), autor));

            if (a.getFrenteNombre() != null) {
                b.tvFrente.setVisibility(View.VISIBLE);
                b.tvFrente.setText(a.getFrenteNombre());
            } else {
                b.tvFrente.setVisibility(View.GONE);
            }

            boolean vencido = ReglasAsiento.plazoVencido(item.getEstado(), a.getFechaLimiteAbsolucion(),
                    System.currentTimeMillis());
            b.tvPlazoVencido.setVisibility(vencido ? View.VISIBLE : View.GONE);

            bindEnvio(ctx, item);
            itemView.setOnClickListener(v -> listener.onAsientoClick(item));
        }

        /** La línea del frente muestra también el código de obra (detalle de obra y «Pendientes»). */
        void mostrarObra(@Nullable String codigoObra, @Nullable String frente) {
            if (codigoObra == null) return;
            Context ctx = itemView.getContext();
            b.tvFrente.setVisibility(View.VISIBLE);
            b.tvFrente.setText(frente != null
                    ? ctx.getString(R.string.pendientes_obra, codigoObra, frente) : codigoObra);
        }

        /** Estado de la operación de envío para los borradores (no es un estado del asiento). */
        private void bindEnvio(Context ctx, AsientoConEnvio item) {
            if (!item.asiento.esBorrador()) {
                b.tvEnvio.setVisibility(View.GONE);
                return;
            }
            EstadoSync sync = item.getEstadoSync();
            int texto;
            int color;
            if (sync == EstadoSync.PENDIENTE) {
                texto = R.string.envio_pendiente;
                color = R.color.estado_observado;
            } else if (sync == EstadoSync.RECHAZADO) {
                texto = R.string.envio_rechazado;
                color = R.color.plazo_vencido;
            } else {
                texto = R.string.envio_no_confirmado;
                color = R.color.text_secondary;
            }
            b.tvEnvio.setVisibility(View.VISIBLE);
            b.tvEnvio.setText(texto);
            b.tvEnvio.setTextColor(ContextCompat.getColor(ctx, color));
        }
    }

    private static final DiffUtil.ItemCallback<AsientoConEnvio> DIFF = new DiffUtil.ItemCallback<AsientoConEnvio>() {
        @Override
        public boolean areItemsTheSame(@NonNull AsientoConEnvio a, @NonNull AsientoConEnvio b) {
            return a.asiento.getLocalId() == b.asiento.getLocalId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull AsientoConEnvio a, @NonNull AsientoConEnvio b) {
            AsientoEntity x = a.asiento;
            AsientoEntity y = b.asiento;
            return Objects.equals(x.getNumeroCorrelativo(), y.getNumeroCorrelativo())
                    && x.getEstado().equals(y.getEstado())
                    && x.getTitulo().equals(y.getTitulo())
                    && x.getTipo().equals(y.getTipo())
                    && Objects.equals(x.getFechaRegistro(), y.getFechaRegistro())
                    && x.getFechaCaptura() == y.getFechaCaptura()
                    && Objects.equals(x.getFechaLimiteAbsolucion(), y.getFechaLimiteAbsolucion())
                    && Objects.equals(x.getFrenteNombre(), y.getFrenteNombre())
                    && Objects.equals(x.getUsuarioNombre(), y.getUsuarioNombre())
                    && Objects.equals(a.estadoSync, b.estadoSync);
        }
    };
}
