package pe.edu.usat.sitelog.ui.mapa;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.Circle;
import com.google.android.gms.maps.model.CircleOptions;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;

import java.util.ArrayList;
import java.util.List;

import pe.edu.usat.sitelog.BuildConfig;
import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.model.FrenteEntity;
import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.data.location.UbicacionLiveData;
import pe.edu.usat.sitelog.databinding.FragmentMapaObraBinding;
import pe.edu.usat.sitelog.domain.GeocercaValidator;
import pe.edu.usat.sitelog.domain.ReglasAsiento;
import pe.edu.usat.sitelog.data.model.EstadoAsiento;
import pe.edu.usat.sitelog.ui.asiento.detalle.AsientoDetalleFragment;
import pe.edu.usat.sitelog.ui.common.AsientoUi;
import pe.edu.usat.sitelog.ui.common.GeocercaUi;
import pe.edu.usat.sitelog.ui.common.ViewModelFactories;
import pe.edu.usat.sitelog.util.FechaUtils;
import pe.edu.usat.sitelog.adapter.FrenteAdapter;

/**
 * Mapa de la obra (Módulo 7): frentes con el círculo real de su geocerca, asientos diferenciados
 * por estado, posición y precisión del usuario, proximidad al frente y «Cómo llegar».
 */
public class MapaObraFragment extends Fragment {

    public static final String ARG_ID_OBRA = "idObra";
    public static final String ARG_CODIGO_OBRA = "codigoObra";
    private static final String TAG_MAPA = "mapa_obra";

    private FragmentMapaObraBinding binding;
    private MapaObraViewModel viewModel;
    @Nullable private GoogleMap mapa;
    private final List<Marker> marcadoresFrentes = new ArrayList<>();
    private final List<Circle> circulosFrentes = new ArrayList<>();
    @Nullable private Marker marcadorCampamento;
    private final List<Marker> marcadoresAsientos = new ArrayList<>();
    private FrenteAdapter frenteAdapter;

    private final ActivityResultLauncher<String[]> permisoUbicacion = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), r -> {
                viewModel.reintentarUbicacion();
                activarMiUbicacion();
            });

    public static Bundle argumentos(int idObra, @NonNull String codigoObra) {
        Bundle args = new Bundle();
        args.putInt(ARG_ID_OBRA, idObra);
        args.putString(ARG_CODIGO_OBRA, codigoObra);
        return args;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentMapaObraBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        int idObra = requireArguments().getInt(ARG_ID_OBRA);
        viewModel = new ViewModelProvider(this, ViewModelFactories.de(
                requireActivity().getApplication(), MapaObraViewModel.class,
                app -> new MapaObraViewModel(app, idObra))).get(MapaObraViewModel.class);

        configurarCapas();
        binding.btnCerrarProximidad.setOnClickListener(v -> viewModel.seleccionarFrente(null));

        if (BuildConfig.MAPS_CONFIGURADO) {
            iniciarMapa();
        } else {
            // Sin API key: la proximidad y «Cómo llegar» siguen disponibles desde la lista.
            binding.contenedorMapa.setVisibility(View.GONE);
            binding.barraCapas.setVisibility(View.GONE); // las capas solo aplican al mapa
            binding.grupoSinMapa.setVisibility(View.VISIBLE);
            frenteAdapter = new FrenteAdapter(viewModel::seleccionarFrente);
            binding.rvFrentes.setLayoutManager(new LinearLayoutManager(requireContext()));
            binding.rvFrentes.setAdapter(frenteAdapter);
            viewModel.getFrentesPorDistancia().observe(getViewLifecycleOwner(), frenteAdapter::submitList);
        }

        viewModel.getProximidad().observe(getViewLifecycleOwner(), this::renderProximidad);

        if (!tienePermiso() && viewModel.debeSolicitarPermiso()) {
            permisoUbicacion.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        viewModel.reintentarUbicacion();
    }

    // ------------------------------------------------------------------ Mapa

    private void iniciarMapa() {
        SupportMapFragment mapFragment = (SupportMapFragment) getChildFragmentManager().findFragmentByTag(TAG_MAPA);
        if (mapFragment == null) {
            mapFragment = SupportMapFragment.newInstance();
            getChildFragmentManager().beginTransaction()
                    .replace(R.id.contenedorMapa, mapFragment, TAG_MAPA)
                    .commitNow();
        }
        mapFragment.getMapAsync(this::onMapaListo);
    }

    private void onMapaListo(@NonNull GoogleMap googleMap) {
        if (binding == null) return;
        mapa = googleMap;
        mapa.getUiSettings().setZoomControlsEnabled(true);
        mapa.getUiSettings().setMapToolbarEnabled(false);
        mapa.setOnMarkerClickListener(marker -> {
            Object tag = marker.getTag();
            if (tag instanceof FrenteEntity) viewModel.seleccionarFrente((FrenteEntity) tag);
            return false; // muestra también la ventana de información
        });
        mapa.setOnInfoWindowClickListener(marker -> {
            Object tag = marker.getTag();
            if (tag instanceof AsientoEntity) abrirAsiento((AsientoEntity) tag);
            // Módulo 7: «Cómo llegar» también hacia el campamento (punto de referencia de la obra).
            if (tag instanceof ObraEntity) {
                ObraEntity o = (ObraEntity) tag;
                GeocercaUi.comoLlegar(requireContext(), o.getLatReferencia(), o.getLonReferencia());
            }
        });
        mapa.setOnMapClickListener(p -> viewModel.seleccionarFrente(null));
        activarMiUbicacion();

        viewModel.getFrentes().observe(getViewLifecycleOwner(), this::dibujarFrentes);
        viewModel.getObra().observe(getViewLifecycleOwner(), this::dibujarCampamento);
        viewModel.getAsientosVisibles().observe(getViewLifecycleOwner(), this::dibujarAsientos);
        viewModel.getCapas().observe(getViewLifecycleOwner(), c -> dibujarFrentes(viewModel.getFrentes().getValue()));
    }

    /** Punto azul con el círculo de precisión del GPS (capa «Mi ubicación» de Google Maps). */
    @SuppressLint("MissingPermission") // verificado en tienePermiso()
    private void activarMiUbicacion() {
        if (mapa != null && tienePermiso()) {
            mapa.setMyLocationEnabled(true);
            mapa.getUiSettings().setMyLocationButtonEnabled(true);
        }
    }

    /** Campamento de la obra (punto de referencia) con un marcador propio; su globo abre «Cómo llegar». */
    private void dibujarCampamento(@Nullable ObraEntity obra) {
        if (mapa == null || binding == null) return;
        if (marcadorCampamento != null) marcadorCampamento.remove();
        marcadorCampamento = null;
        if (obra == null || (obra.getLatReferencia() == 0 && obra.getLonReferencia() == 0)) return;
        marcadorCampamento = mapa.addMarker(new MarkerOptions()
                .position(new LatLng(obra.getLatReferencia(), obra.getLonReferencia()))
                .title(getString(R.string.mapa_campamento))
                .snippet(getString(R.string.mapa_snippet_campamento))
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ROSE)));
        if (marcadorCampamento != null) marcadorCampamento.setTag(obra);
    }

    private void dibujarFrentes(@Nullable List<FrenteEntity> frentes) {
        if (mapa == null || binding == null) return;
        for (Marker m : marcadoresFrentes) m.remove();
        for (Circle c : circulosFrentes) c.remove();
        marcadoresFrentes.clear();
        circulosFrentes.clear();
        if (frentes == null) return;

        CapasMapa capas = viewModel.getCapas().getValue();
        boolean visibles = capas == null || capas.frentes;
        Context ctx = requireContext();
        int primario = ContextCompat.getColor(ctx, R.color.primary);
        LatLngBounds.Builder limites = new LatLngBounds.Builder();

        for (FrenteEntity f : frentes) {
            LatLng centro = new LatLng(f.getLatitud(), f.getLongitud());
            limites.include(centro);
            if (!visibles) continue;
            // Geocerca circular real del frente (centro + radio), sección 8.
            circulosFrentes.add(mapa.addCircle(new CircleOptions()
                    .center(centro)
                    .radius(f.getRadioMetros())
                    .strokeColor(primario)
                    .strokeWidth(4f)
                    .fillColor(ColorUtils.setAlphaComponent(primario, 40))));
            Marker m = mapa.addMarker(new MarkerOptions()
                    .position(centro)
                    .title(f.getNombreSector())
                    .snippet(getString(R.string.mapa_snippet_frente, f.getRadioMetros()))
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)));
            if (m != null) {
                m.setTag(f);
                marcadoresFrentes.add(m);
            }
        }
        encuadrarSiEsPrimeraVez(frentes, limites);
    }

    private void encuadrarSiEsPrimeraVez(List<FrenteEntity> frentes, LatLngBounds.Builder limites) {
        if (mapa == null || !viewModel.consumirCamaraInicial()) return;
        if (frentes.size() > 1) {
            int margen = getResources().getDimensionPixelSize(R.dimen.espacio_xxl) * 2;
            binding.contenedorMapa.post(() -> {
                if (mapa != null) mapa.moveCamera(CameraUpdateFactory.newLatLngBounds(limites.build(), margen));
            });
        } else if (frentes.size() == 1) {
            FrenteEntity f = frentes.get(0);
            mapa.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(f.getLatitud(), f.getLongitud()), 17f));
        } else {
            ObraEntity obra = viewModel.getObra().getValue();
            if (obra != null) {
                mapa.moveCamera(CameraUpdateFactory.newLatLngZoom(
                        new LatLng(obra.getLatReferencia(), obra.getLonReferencia()), 15f));
            }
        }
    }

    /** Asientos por estado: azul Registrado, ámbar Observado, verde Cerrado, rojo si el plazo venció. */
    private void dibujarAsientos(@Nullable List<AsientoEntity> asientos) {
        if (mapa == null) return;
        for (Marker m : marcadoresAsientos) m.remove();
        marcadoresAsientos.clear();
        if (asientos == null) return;
        long ahora = System.currentTimeMillis();
        for (AsientoEntity a : asientos) {
            if (a.getLatRegistro() == null || a.getLonRegistro() == null) continue;
            EstadoAsiento estado = EstadoAsiento.desdeApi(a.getEstado());
            boolean vencido = ReglasAsiento.plazoVencido(estado, a.getFechaLimiteAbsolucion(), ahora);
            Marker m = mapa.addMarker(new MarkerOptions()
                    .position(new LatLng(a.getLatRegistro(), a.getLonRegistro()))
                    .title(getString(R.string.mapa_titulo_asiento,
                            AsientoUi.numero(requireContext(), a.getNumeroCorrelativo()),
                            AsientoUi.tipo(requireContext(), a.getTipo())))
                    .snippet(snippetAsiento(a, estado, vencido))
                    .icon(BitmapDescriptorFactory.defaultMarker(tono(estado, vencido)))
                    .alpha(0.9f));
            if (m != null) {
                m.setTag(a);
                marcadoresAsientos.add(m);
            }
        }
    }

    private String snippetAsiento(AsientoEntity a, @Nullable EstadoAsiento estado, boolean vencido) {
        String est = estado != null ? getString(estado.getEtiqueta()) : a.getEstado();
        if (vencido) est = est + " · " + getString(R.string.indicador_plazo_vencido);
        long fecha = AsientoUi.fechaReferencia(a);
        return getString(R.string.mapa_snippet_asiento, est, FechaUtils.formatoFecha(fecha));
    }

    private static float tono(@Nullable EstadoAsiento estado, boolean vencido) {
        if (vencido) return BitmapDescriptorFactory.HUE_RED;
        if (estado == EstadoAsiento.OBSERVADO) return BitmapDescriptorFactory.HUE_ORANGE;
        if (estado == EstadoAsiento.CERRADO) return BitmapDescriptorFactory.HUE_GREEN;
        return BitmapDescriptorFactory.HUE_BLUE;
    }

    // ------------------------------------------------------------------ Capas

    private void configurarCapas() {
        binding.chipFrentes.setOnCheckedChangeListener((c, v) -> viewModel.cambiarCapas(capas().conFrentes(v)));
        binding.chipRegistrados.setOnCheckedChangeListener((c, v) -> viewModel.cambiarCapas(capas().conRegistrados(v)));
        binding.chipObservados.setOnCheckedChangeListener((c, v) -> viewModel.cambiarCapas(capas().conObservados(v)));
        binding.chipCerrados.setOnCheckedChangeListener((c, v) -> viewModel.cambiarCapas(capas().conCerrados(v)));
        binding.chipVencidos.setOnCheckedChangeListener((c, v) -> viewModel.cambiarCapas(capas().conSoloPlazoVencido(v)));
        viewModel.getCapas().observe(getViewLifecycleOwner(), c -> {
            // Con «solo plazo vencido» los filtros por estado no aplican.
            binding.chipRegistrados.setEnabled(!c.soloPlazoVencido);
            binding.chipObservados.setEnabled(!c.soloPlazoVencido);
            binding.chipCerrados.setEnabled(!c.soloPlazoVencido);
        });
    }

    @NonNull
    private CapasMapa capas() {
        CapasMapa c = viewModel.getCapas().getValue();
        return c != null ? c : CapasMapa.todas();
    }

    // ------------------------------------------------------------------ Proximidad

    private void renderProximidad(@Nullable MapaObraViewModel.Proximidad p) {
        if (p == null) {
            binding.cardProximidad.setVisibility(View.GONE);
            return;
        }
        binding.cardProximidad.setVisibility(View.VISIBLE);
        FrenteEntity f = p.frente;
        binding.tvFrenteNombre.setText(f.getNombreSector());
        binding.btnComoLlegar.setOnClickListener(v ->
                GeocercaUi.comoLlegar(requireContext(), f.getLatitud(), f.getLongitud()));

        int color = R.color.text_secondary;
        String estado;
        binding.tvProximidadFormula.setVisibility(View.GONE);
        if (p.fuente == UbicacionLiveData.Estado.SIN_PERMISO) {
            estado = getString(R.string.geocerca_sin_permiso);
        } else if (p.fuente == UbicacionLiveData.Estado.GPS_DESACTIVADO) {
            estado = getString(R.string.geocerca_gps_desactivado);
        } else if (p.evaluacion == null) {
            estado = getString(R.string.geocerca_buscando);
        } else {
            GeocercaValidator.Evaluacion ev = p.evaluacion;
            estado = getString(R.string.mapa_distancia_frente, FrenteAdapter.distancia(ev.distanciaM),
                    getString(GeocercaUi.texto(ev.resultado)));
            color = GeocercaUi.color(ev.resultado);
            binding.tvProximidadFormula.setVisibility(View.VISIBLE);
            binding.tvProximidadFormula.setText(GeocercaUi.formula(requireContext(), ev));
        }
        binding.tvProximidadEstado.setText(estado);
        binding.tvProximidadEstado.setTextColor(ContextCompat.getColor(requireContext(), color));
    }

    // ------------------------------------------------------------------

    private void abrirAsiento(@NonNull AsientoEntity a) {
        NavHostFragment.findNavController(this).navigate(R.id.action_mapaObra_to_asientoDetalle,
                AsientoDetalleFragment.argumentos(a.getLocalId()));
    }

    private boolean tienePermiso() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onDestroyView() {
        mapa = null;
        marcadoresFrentes.clear();
        circulosFrentes.clear();
        marcadoresAsientos.clear();
        super.onDestroyView();
        binding = null;
    }
}
