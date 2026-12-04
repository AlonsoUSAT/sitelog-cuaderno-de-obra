package pe.edu.usat.sitelog.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Objects;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;
import pe.edu.usat.sitelog.databinding.ItemUsuarioBinding;

/** Tarjetas de la lista de cuentas (Administrador). Solo presentación. */
public class UsuarioAdapter extends ListAdapter<UsuarioResponse, UsuarioAdapter.UsuarioViewHolder> {

    public interface OnUsuarioClickListener {
        void onUsuarioClick(@NonNull UsuarioResponse usuario);
    }

    private final OnUsuarioClickListener listener;

    public UsuarioAdapter(@NonNull OnUsuarioClickListener listener) {
        super(DIFF);
        this.listener = listener;
    }

    @NonNull
    @Override
    public UsuarioViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new UsuarioViewHolder(ItemUsuarioBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull UsuarioViewHolder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    static final class UsuarioViewHolder extends RecyclerView.ViewHolder {
        private final ItemUsuarioBinding b;

        UsuarioViewHolder(@NonNull ItemUsuarioBinding binding) {
            super(binding.getRoot());
            this.b = binding;
        }

        void bind(@NonNull UsuarioResponse u, @NonNull OnUsuarioClickListener listener) {
            Context ctx = itemView.getContext();
            b.tvNombre.setText(u.nombre);
            b.tvCorreo.setText(u.correo);
            Rol rol = Rol.desdeApi(u.rol);
            b.chipRol.setText(rol != null ? ctx.getString(rol.getEtiqueta()) : u.rol);
            if (Rol.ADMINISTRADOR == rol) {
                b.tvObra.setText(R.string.usuarios_obra_todas);
            } else {
                // Un usuario inactivo no aparece al asignar responsables: no se le dice «Libre».
                b.tvObra.setText(u.obraActual != null ? ctx.getString(R.string.usuarios_obra_actual, u.obraActual)
                        : ctx.getString(u.estaActivo() ? R.string.usuarios_libre : R.string.usuarios_libre_inactivo));
            }
            b.tvInactivo.setVisibility(u.estaActivo() ? View.GONE : View.VISIBLE);
            itemView.setAlpha(u.estaActivo() ? 1f : 0.7f);
            itemView.setOnClickListener(v -> listener.onUsuarioClick(u));
        }
    }

    private static final DiffUtil.ItemCallback<UsuarioResponse> DIFF = new DiffUtil.ItemCallback<UsuarioResponse>() {
        @Override
        public boolean areItemsTheSame(@NonNull UsuarioResponse a, @NonNull UsuarioResponse b) {
            return a.id == b.id;
        }

        @Override
        public boolean areContentsTheSame(@NonNull UsuarioResponse a, @NonNull UsuarioResponse b) {
            return Objects.equals(a.nombre, b.nombre) && Objects.equals(a.rol, b.rol)
                    && a.estaActivo() == b.estaActivo() && Objects.equals(a.obraActual, b.obraActual);
        }
    };
}
