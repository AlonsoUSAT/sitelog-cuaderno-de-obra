package pe.edu.usat.sitelog.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Locale;
import java.util.Objects;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.FrenteEntity;
import pe.edu.usat.sitelog.databinding.ItemFrenteBinding;
import pe.edu.usat.sitelog.domain.GeocercaValidator;
import pe.edu.usat.sitelog.ui.common.GeocercaUi;
import pe.edu.usat.sitelog.ui.mapa.MapaObraViewModel;

/** Frentes ordenados por distancia, para cuando no hay API key de Maps. */
public class FrenteAdapter extends ListAdapter<MapaObraViewModel.FrenteConDistancia, FrenteAdapter.VH> {

    public interface OnFrenteClick {
        void onFrenteClick(@NonNull FrenteEntity frente);
    }

    private final OnFrenteClick listener;

    public FrenteAdapter(@NonNull OnFrenteClick listener) {
        super(DIFF);
        this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(ItemFrenteBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        holder.bind(getItem(position), listener);
    }

    /** «850 m» o «1.8 km». */
    @NonNull
    public static String distancia(double metros) {
        return metros < 1000
                ? String.format(Locale.US, "%.0f m", metros)
                : String.format(Locale.US, "%.1f km", metros / 1000);
    }

    static final class VH extends RecyclerView.ViewHolder {
        private final ItemFrenteBinding b;

        VH(@NonNull ItemFrenteBinding b) {
            super(b.getRoot());
            this.b = b;
        }

        void bind(@NonNull MapaObraViewModel.FrenteConDistancia item, @NonNull OnFrenteClick listener) {
            Context ctx = itemView.getContext();
            FrenteEntity f = item.frente;
            GeocercaValidator.Evaluacion ev = item.evaluacion;
            b.tvNombre.setText(f.getNombreSector());
            String radio = String.format(Locale.US, "%.0f m", f.getRadioMetros());
            if (ev != null) {
                b.tvDetalle.setText(ctx.getString(R.string.mapa_frente_detalle,
                        distancia(ev.distanciaM), radio, ctx.getString(GeocercaUi.texto(ev.resultado))));
                b.ivEstado.setColorFilter(ContextCompat.getColor(ctx, GeocercaUi.color(ev.resultado)));
            } else {
                b.tvDetalle.setText(ctx.getString(R.string.mapa_frente_sin_ubicacion, radio));
                b.ivEstado.setColorFilter(ContextCompat.getColor(ctx, R.color.primary));
            }
            itemView.setOnClickListener(v -> listener.onFrenteClick(f));
        }
    }

    private static final DiffUtil.ItemCallback<MapaObraViewModel.FrenteConDistancia> DIFF =
            new DiffUtil.ItemCallback<MapaObraViewModel.FrenteConDistancia>() {
                @Override
                public boolean areItemsTheSame(@NonNull MapaObraViewModel.FrenteConDistancia a,
                                               @NonNull MapaObraViewModel.FrenteConDistancia b) {
                    return a.frente.getId() == b.frente.getId();
                }

                @Override
                public boolean areContentsTheSame(@NonNull MapaObraViewModel.FrenteConDistancia a,
                                                  @NonNull MapaObraViewModel.FrenteConDistancia b) {
                    return Objects.equals(a.frente.getNombreSector(), b.frente.getNombreSector())
                            && distanciaRedondeada(a) == distanciaRedondeada(b)
                            && Objects.equals(resultado(a), resultado(b));
                }

                private long distanciaRedondeada(MapaObraViewModel.FrenteConDistancia x) {
                    return x.evaluacion != null ? Math.round(x.evaluacion.distanciaM) : -1;
                }

                private Object resultado(MapaObraViewModel.FrenteConDistancia x) {
                    return x.evaluacion != null ? x.evaluacion.resultado : null;
                }
            };
}
