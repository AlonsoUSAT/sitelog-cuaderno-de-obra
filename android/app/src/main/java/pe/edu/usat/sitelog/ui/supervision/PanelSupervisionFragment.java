package pe.edu.usat.sitelog.ui.supervision;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import pe.edu.usat.sitelog.util.FormatoNumero;
import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.remote.dto.response.KpisResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.databinding.FragmentPanelSupervisionBinding;
import pe.edu.usat.sitelog.databinding.ItemKpiBinding;
import pe.edu.usat.sitelog.util.FechaUtils;

/** Panel con indicadores por rol (Módulo 8): Supervisor y Administrador ven categorías distintas. */
public class PanelSupervisionFragment extends Fragment {

    private FragmentPanelSupervisionBinding binding;
    private PanelSupervisionViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentPanelSupervisionBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(PanelSupervisionViewModel.class);
        binding.swipeRefresh.setColorSchemeResources(R.color.primary);
        binding.swipeRefresh.setOnRefreshListener(viewModel::refrescar);
        binding.estadoError.btnReintentar.setOnClickListener(v -> viewModel.refrescar());
        viewModel.getEstado().observe(getViewLifecycleOwner(), this::render);
    }

    private void render(@NonNull PanelSupervisionViewModel.Estado e) {
        binding.swipeRefresh.setRefreshing(e.cargando);
        boolean hayDatos = e.copia != null;
        binding.contenido.setVisibility(hayDatos ? View.VISIBLE : View.GONE);
        boolean errorSinDatos = !hayDatos && e.error != null;
        binding.estadoError.getRoot().setVisibility(errorSinDatos ? View.VISIBLE : View.GONE);
        if (errorSinDatos) {
            binding.estadoError.tvTitulo.setText(R.string.panel_error_titulo);
            binding.estadoError.tvMensaje.setText(ApiErrorMapper.mensajeParaUsuario(requireContext(), e.error));
        }

        binding.tvAviso.setVisibility(e.esCopiaAntigua() ? View.VISIBLE : View.GONE);
        if (e.esCopiaAntigua()) {
            binding.tvAviso.setText(getString(R.string.panel_copia_antigua,
                    FechaUtils.formatoFechaHora(e.copia.fecha),
                    ApiErrorMapper.mensajeParaUsuario(requireContext(), e.error)));
        }
        if (!hayDatos) return;

        KpisResponse k = e.copia.kpis;

        // Categorías de tres indicadores, distintas por rol.
        boolean admin = viewModel.esAdministrador();
        binding.tvSeccion3.setVisibility(admin ? View.GONE : View.VISIBLE);
        binding.grupo3.setVisibility(admin ? View.GONE : View.VISIBLE);
        if (admin) {
            binding.tvSeccion1.setText(R.string.panel_seccion_obras_equipo);
            llenar(binding.grupo1,
                    new Kpi(k.obrasActivas(), R.string.panel_obras_activas, R.color.estado_registrado),
                    new Kpi(k.residentesLibres, R.string.panel_residentes_libres, R.color.estado_cerrado),
                    new Kpi(k.supervisoresLibres, R.string.panel_supervisores_libres, R.color.estado_cerrado));
            binding.tvSeccion2.setText(R.string.panel_seccion_cumplimiento);
            llenar(binding.grupo2,
                    new Kpi(k.consultasSinAbsolver, R.string.panel_consultas_sin_absolver, R.color.estado_observado),
                    new Kpi(k.obrasConObservaciones, R.string.panel_obras_con_observaciones, R.color.estado_observado),
                    new Kpi(k.incidenciasAbiertas, R.string.panel_incidencias_abiertas, R.color.plazo_vencido));
        } else {
            // consultas sin absolver, plazos vencidos, asientos Registrados,
            // Observados y Cerrados, e incidencias abiertas; además, el avance de su obra.
            binding.tvSeccion1.setText(R.string.panel_seccion_accion);
            llenar(binding.grupo1,
                    new Kpi(k.consultasSinAbsolver, R.string.panel_consultas_sin_absolver, R.color.estado_observado),
                    new Kpi(k.plazosVencidos, R.string.panel_plazos_vencidos, R.color.plazo_vencido),
                    new Kpi(k.plazosPorVencer48h, R.string.panel_plazos_por_vencer, R.color.estado_observado));
            binding.tvSeccion2.setText(R.string.panel_seccion_asientos_obra);
            llenar(binding.grupo2,
                    new Kpi(k.asientosRegistrados, R.string.estado_registrado, R.color.estado_registrado),
                    new Kpi(k.asientosObservados, R.string.estado_observado, R.color.estado_observado),
                    new Kpi(k.asientosCerrados, R.string.estado_cerrado, R.color.estado_cerrado));
            binding.tvSeccion3.setText(R.string.panel_seccion_avance);
            llenar(binding.grupo3,
                    new Kpi(k.cerradosEsteMes, R.string.panel_cerrados_mes, R.color.estado_cerrado),
                    new Kpi(k.nuevosUltimos7Dias, R.string.panel_actividad_semana, R.color.estado_registrado),
                    new Kpi(k.incidenciasAbiertas, R.string.panel_incidencias_abiertas, R.color.plazo_vencido));
        }
    }

    /** Dibuja las tarjetas en filas de 3: cada categoría ocupa una sola fila en teléfono y en tablet. */
    private void llenar(LinearLayout grupo, Kpi... kpis) {
        grupo.removeAllViews();
        int columnas = getResources().getInteger(R.integer.columnas_kpi);
        LinearLayout fila = null;
        for (int i = 0; i < kpis.length; i++) {
            if (i % columnas == 0) {
                fila = new LinearLayout(requireContext());
                fila.setOrientation(LinearLayout.HORIZONTAL);
                fila.setBaselineAligned(false);
                grupo.addView(fila);
            }
            ItemKpiBinding t = ItemKpiBinding.inflate(getLayoutInflater(), fila, false);
            // Todas las tarjetas de la fila con el mismo alto, aunque una etiqueta ocupe menos líneas.
            t.getRoot().getLayoutParams().height = ViewGroup.LayoutParams.MATCH_PARENT;
            Kpi kpi = kpis[i];
            int color = ContextCompat.getColor(requireContext(), kpi.color);
            // Cifra abreviada desde 10 000 («12.5 mil»); TalkBack lee el número completo con su etiqueta.
            t.tvValor.setText(FormatoNumero.compacto(kpi.valor));
            t.getRoot().setContentDescription(FormatoNumero.completo(kpi.valor) + " " + getString(kpi.etiqueta));
            // Un indicador de alerta en cero no se pinta de color: no hay nada que atender.
            t.tvValor.setTextColor(kpi.valor > 0 ? color : ContextCompat.getColor(requireContext(), R.color.text_primary));
            t.tvEtiqueta.setText(kpi.etiqueta);
            t.franja.setBackgroundColor(color);
            fila.addView(t.getRoot());
        }
    }

    private static final class Kpi {
        final int valor;
        @StringRes final int etiqueta;
        @ColorRes final int color;

        Kpi(int valor, @StringRes int etiqueta, @ColorRes int color) {
            this.valor = valor;
            this.etiqueta = etiqueta;
            this.color = color;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
