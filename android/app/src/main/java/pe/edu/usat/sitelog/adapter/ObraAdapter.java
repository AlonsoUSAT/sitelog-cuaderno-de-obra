package pe.edu.usat.sitelog.adapter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Objects;

import pe.edu.usat.sitelog.util.FormatoNumero;
import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.databinding.ItemObraBinding;
import pe.edu.usat.sitelog.data.model.EstadoObra;

/** Tarjetas de obra. Solo presentación: no contiene lógica de negocio. */
public class ObraAdapter extends ListAdapter<ObraEntity, ObraAdapter.ObraViewHolder> {

    public interface OnObraClickListener {
        void onObraClick(@NonNull ObraEntity obra);
    }

    private final OnObraClickListener listener;

    public ObraAdapter(@NonNull OnObraClickListener listener) {
        super(DIFF);
        this.listener = listener;
    }

    @NonNull
    @Override
    public ObraViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemObraBinding binding = ItemObraBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ObraViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ObraViewHolder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    static final class ObraViewHolder extends RecyclerView.ViewHolder {

        private final ItemObraBinding binding;

        ObraViewHolder(@NonNull ItemObraBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull ObraEntity obra, @NonNull OnObraClickListener listener) {
            Context ctx = itemView.getContext();
            String sinAsignar = ctx.getString(R.string.obra_sin_asignar);

            binding.tvCodigoContrato.setText(obra.getCodigoContrato());
            binding.tvNombreObra.setText(obra.getNombre());
            binding.tvResidente.setText(ctx.getString(R.string.obra_residente,
                    obra.getResidenteNombre() != null ? obra.getResidenteNombre() : sinAsignar));
            binding.tvSupervisor.setText(ctx.getString(R.string.obra_supervisor,
                    obra.getSupervisorNombre() != null ? obra.getSupervisorNombre() : sinAsignar));

            pintarEstado(ctx, obra.getEstado());

            binding.tvRegistrados.setText(FormatoNumero.compacto(obra.getRegistrados()));
            binding.tvObservados.setText(FormatoNumero.compacto(obra.getObservados()));
            binding.tvCerrados.setText(FormatoNumero.compacto(obra.getCerrados()));
            binding.tvFrentes.setText(ctx.getResources().getQuantityString(
                    R.plurals.obra_frentes, obra.getFrentesActivos(), obra.getFrentesActivos()));
            binding.tvSinAbsolver.setText(ctx.getResources().getQuantityString(
                    R.plurals.obra_consultas_sin_absolver,
                    obra.getConsultasSinAbsolver(), obra.getConsultasSinAbsolver()));
            binding.tvSinAbsolver.setVisibility(obra.getConsultasSinAbsolver() > 0 ? View.VISIBLE : View.GONE);

            // Obra en la que el usuario estuvo antes: la ve, pero ya no registra ni responde.
            binding.tvObraAnterior.setVisibility(obra.isAsignacionVigente() ? View.GONE : View.VISIBLE);

            if (obra.getPlazosVencidos() > 0) {
                binding.tvPlazoVencido.setVisibility(View.VISIBLE);
                binding.tvPlazoVencido.setText(ctx.getResources().getQuantityString(
                        R.plurals.obra_plazos_vencidos, obra.getPlazosVencidos(), obra.getPlazosVencidos()));
            } else {
                binding.tvPlazoVencido.setVisibility(View.GONE);
            }

            itemView.setOnClickListener(v -> listener.onObraClick(obra));
        }

        private void pintarEstado(Context ctx, String estadoApi) {
            EstadoObra estado = EstadoObra.desdeApi(estadoApi);
            int color = ContextCompat.getColor(ctx, estado != null ? estado.getColor() : R.color.text_secondary);
            binding.chipEstadoObra.setText(estadoApi);
            binding.chipEstadoObra.setTextColor(color);
            binding.chipEstadoObra.setChipStrokeColor(ColorStateList.valueOf(color));
        }
    }

    private static final DiffUtil.ItemCallback<ObraEntity> DIFF = new DiffUtil.ItemCallback<ObraEntity>() {
        @Override
        public boolean areItemsTheSame(@NonNull ObraEntity a, @NonNull ObraEntity b) {
            return a.getId() == b.getId();
        }

        @Override
        public boolean areContentsTheSame(@NonNull ObraEntity a, @NonNull ObraEntity b) {
            return Objects.equals(a.getCodigoContrato(), b.getCodigoContrato())
                    && Objects.equals(a.getNombre(), b.getNombre())
                    && Objects.equals(a.getEstado(), b.getEstado())
                    && Objects.equals(a.getResidenteNombre(), b.getResidenteNombre())
                    && Objects.equals(a.getSupervisorNombre(), b.getSupervisorNombre())
                    && a.getRegistrados() == b.getRegistrados()
                    && a.getObservados() == b.getObservados()
                    && a.getCerrados() == b.getCerrados()
                    && a.getConsultasSinAbsolver() == b.getConsultasSinAbsolver()
                    && a.getPlazosVencidos() == b.getPlazosVencidos()
                    && a.isAsignacionVigente() == b.isAsignacionVigente()
                    && java.util.Objects.equals(a.getAdministradorNombre(), b.getAdministradorNombre())
                    && a.getFrentesActivos() == b.getFrentesActivos();
        }
    };
}
