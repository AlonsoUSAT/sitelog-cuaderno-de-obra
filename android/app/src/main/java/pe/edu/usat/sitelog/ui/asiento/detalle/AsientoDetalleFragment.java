package pe.edu.usat.sitelog.ui.asiento.detalle;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;
import java.util.Locale;

import pe.edu.usat.sitelog.BuildConfig;
import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.model.AsientoEntity;
import pe.edu.usat.sitelog.data.model.IncidenciaEntity;
import pe.edu.usat.sitelog.data.local.relation.AsientoConEnvio;
import pe.edu.usat.sitelog.data.local.relation.IncidenciaConEnvio;
import pe.edu.usat.sitelog.data.mapper.IncidenciaMapper;
import pe.edu.usat.sitelog.data.remote.api.RecursosProtegidos;
import pe.edu.usat.sitelog.ui.common.AlCambiarTexto;
import pe.edu.usat.sitelog.ui.common.FotoCompletaDialogFragment;
import pe.edu.usat.sitelog.data.remote.dto.response.EvidenciaResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.AsientoResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.AsientoVinculadoResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.HistorialResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.RespuestaResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.databinding.DialogComentarioBinding;
import pe.edu.usat.sitelog.databinding.FragmentAsientoDetalleBinding;
import pe.edu.usat.sitelog.databinding.ItemDatoBinding;
import pe.edu.usat.sitelog.databinding.ItemIncidenciaBinding;
import pe.edu.usat.sitelog.databinding.ItemRespuestaBinding;
import pe.edu.usat.sitelog.domain.ReglasTexto;
import pe.edu.usat.sitelog.domain.AccionAsiento;
import pe.edu.usat.sitelog.domain.ReglasAsiento;
import pe.edu.usat.sitelog.data.model.EstadoAsiento;
import pe.edu.usat.sitelog.data.model.EstadoIncidencia;
import pe.edu.usat.sitelog.data.model.EstadoSync;
import pe.edu.usat.sitelog.data.model.TipoIncidencia;
import pe.edu.usat.sitelog.data.repository.AsientoRepository.DetalleAsiento;
import pe.edu.usat.sitelog.ui.asiento.registro.RegistroAsientoFragment;
import pe.edu.usat.sitelog.ui.common.AsientoUi;
import pe.edu.usat.sitelog.ui.common.MensajesNavegacion;
import pe.edu.usat.sitelog.ui.ficha.FichaFragment;
import pe.edu.usat.sitelog.ui.incidencia.RegistroIncidenciaFragment;
import pe.edu.usat.sitelog.ui.common.ViewModelFactories;
import pe.edu.usat.sitelog.ui.obradetalle.ObraDetalleFragment;
import pe.edu.usat.sitelog.util.FechaUtils;
import pe.edu.usat.sitelog.util.Resource;

/** Detalle de un asiento con su estado de envío, respuestas, historial y acciones (Módulos 2 y 3). */
public class AsientoDetalleFragment extends Fragment {

    public static final String ARG_LOCAL_ID = "asientoLocalId";
    private static final String ARG_DESDE_PENDIENTES = "desdePendientes";

    private FragmentAsientoDetalleBinding binding;
    private AsientoDetalleViewModel viewModel;
    /** Correlativo del asiento de referencia (si está en caché). */
    @Nullable private Integer correlativoReferencia;

    public static Bundle argumentos(long asientoLocalId) {
        Bundle args = new Bundle();
        args.putLong(ARG_LOCAL_ID, asientoLocalId);
        return args;
    }

    /** Abierto desde Pendientes: «Atrás» vuelve directo a Pendientes (la obra queda debajo en la pila). */
    public static Bundle argumentosDesdePendientes(long asientoLocalId) {
        Bundle args = argumentos(asientoLocalId);
        args.putBoolean(ARG_DESDE_PENDIENTES, true);
        return args;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentAsientoDetalleBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        long localId = requireArguments().getLong(ARG_LOCAL_ID);
        if (requireArguments().getBoolean(ARG_DESDE_PENDIENTES)) {
            // Se abrió desde Pendientes (la obra está debajo para los formularios): Atrás vuelve a Pendientes.
            requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(),
                    new androidx.activity.OnBackPressedCallback(true) {
                        @Override
                        public void handleOnBackPressed() {
                            if (!NavHostFragment.findNavController(AsientoDetalleFragment.this)
                                    .popBackStack(R.id.pendientesFragment, false)) {
                                setEnabled(false);
                                requireActivity().getOnBackPressedDispatcher().onBackPressed();
                            }
                        }
                    });
        }
        viewModel = new ViewModelProvider(this, ViewModelFactories.de(
                requireActivity().getApplication(), AsientoDetalleViewModel.class,
                app -> new AsientoDetalleViewModel(app, localId))).get(AsientoDetalleViewModel.class);

        binding.btnReintentarRemoto.setOnClickListener(v -> viewModel.cargarDetalleRemoto());
        binding.btnReintentar.setOnClickListener(v -> viewModel.reintentarEnvio());
        binding.btnEliminar.setOnClickListener(v -> confirmarEliminar());
        binding.btnProbarIdempotencia.setOnClickListener(v -> viewModel.probarIdempotencia());

        viewModel.getAsiento().observe(getViewLifecycleOwner(), this::renderAsiento);
        // Al conocer la obra (vigente o anterior) se recalculan las acciones disponibles.
        viewModel.getObra().observe(getViewLifecycleOwner(), o -> renderAcciones(viewModel.getAsiento().getValue()));
        viewModel.getReferencia().observe(getViewLifecycleOwner(), ref -> {
            correlativoReferencia = ref != null ? ref.getNumeroCorrelativo() : null;
            AsientoConEnvio actual = viewModel.getAsiento().getValue();
            if (actual != null) renderDatos(actual.asiento);
        });
        viewModel.getDetalleRemoto().observe(getViewLifecycleOwner(), this::renderRemoto);
        viewModel.getIncidencias().observe(getViewLifecycleOwner(), this::renderIncidencias);
        MensajesNavegacion.escuchar(this, binding.getRoot());
        viewModel.getProcesando().observe(getViewLifecycleOwner(), p -> {
            binding.pbProcesando.setVisibility(Boolean.TRUE.equals(p) ? View.VISIBLE : View.GONE);
            renderAcciones(viewModel.getAsiento().getValue());
            renderIncidencias(viewModel.getIncidencias().getValue());
        });
        viewModel.getMensaje().observe(getViewLifecycleOwner(), e -> {
            String m = e.consumir();
            if (m != null) Snackbar.make(binding.getRoot(), m, Snackbar.LENGTH_LONG).show();
        });
        viewModel.getError().observe(getViewLifecycleOwner(), e -> {
            AppError err = e.consumir();
            if (err != null) {
                Snackbar.make(binding.getRoot(), ApiErrorMapper.mensajeParaUsuario(requireContext(), err),
                        Snackbar.LENGTH_LONG).show();
            }
        });
        viewModel.getEliminado().observe(getViewLifecycleOwner(), e -> {
            if (e.consumir() != null) {
                ObraDetalleFragment.publicarMensaje(this, getString(R.string.detalle_borrador_eliminado));
                NavHostFragment.findNavController(this).popBackStack();
            }
        });
    }

    // ------------------------------------------------------------------ Contenido (Room)

    private void renderAsiento(@Nullable AsientoConEnvio item) {
        if (item == null) return;
        AsientoEntity a = item.asiento;

        binding.tvNumero.setText(AsientoUi.numero(requireContext(), a.getNumeroCorrelativo()));
        binding.tvTipo.setText(AsientoUi.tipo(requireContext(), a.getTipo()));
        AsientoUi.pintarEstado(binding.chipEstado, a.getEstado());
        binding.tvTitulo.setText(a.getTitulo().isEmpty() ? getString(R.string.asiento_sin_titulo) : a.getTitulo());
        binding.tvDescripcion.setText(a.getDescripcion().isEmpty()
                ? getString(R.string.detalle_sin_descripcion) : a.getDescripcion());
        binding.tvPlazoVencido.setVisibility(ReglasAsiento.plazoVencido(item.getEstado(),
                a.getFechaLimiteAbsolucion(), System.currentTimeMillis()) ? View.VISIBLE : View.GONE);

        renderEnvio(item);
        renderDatos(a);
        renderAcciones(item);
        binding.seccionRemota.setVisibility(a.getIdServidor() != null ? View.VISIBLE : View.GONE);
        // Demostración R1 solo para asientos enviados desde este dispositivo y solo en debug.
        boolean demoIdempotencia = BuildConfig.DEBUG && a.getUuidOperacion() != null && a.getIdServidor() != null;
        binding.btnProbarIdempotencia.setVisibility(demoIdempotencia ? View.VISIBLE : View.GONE);

        boolean cerrado = EstadoAsiento.CERRADO.name().equals(a.getEstado()) && a.getIdServidor() != null;
        binding.btnVerFicha.setVisibility(cerrado ? View.VISIBLE : View.GONE);
        binding.btnVerFicha.setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(
                R.id.action_asientoDetalle_to_ficha,
                FichaFragment.argumentos(a.getIdServidor(), AsientoUi.numero(requireContext(), a.getNumeroCorrelativo()))));
    }

    /** Tarjeta de envío para borradores: estado de la operación y acciones locales. */
    private void renderEnvio(AsientoConEnvio item) {
        if (!item.asiento.esBorrador()) {
            binding.cardEnvio.setVisibility(View.GONE);
            return;
        }
        binding.cardEnvio.setVisibility(View.VISIBLE);
        EstadoSync sync = item.getEstadoSync();
        int color;
        if (sync == EstadoSync.PENDIENTE) {
            binding.tvEnvioEstado.setText(R.string.detalle_envio_pendiente);
            binding.tvEnvioDetalle.setText(R.string.detalle_envio_pendiente_ayuda);
            color = R.color.estado_observado;
        } else if (sync == EstadoSync.RECHAZADO) {
            binding.tvEnvioEstado.setText(R.string.detalle_envio_rechazado);
            binding.tvEnvioDetalle.setText(getString(R.string.detalle_envio_rechazado_ayuda,
                    item.ultimoError != null ? item.ultimoError : getString(R.string.error_desconocido)));
            color = R.color.plazo_vencido;
        } else {
            binding.tvEnvioEstado.setText(R.string.detalle_envio_borrador);
            binding.tvEnvioDetalle.setText(R.string.detalle_envio_borrador_ayuda);
            color = R.color.estado_borrador;
        }
        binding.tvEnvioEstado.setTextColor(ContextCompat.getColor(requireContext(), color));

        boolean editable = item.esEditable();
        binding.btnEditar.setVisibility(editable ? View.VISIBLE : View.GONE);
        binding.btnEliminar.setVisibility(editable ? View.VISIBLE : View.GONE);
        binding.btnReintentar.setVisibility(item.estaEnCola() ? View.VISIBLE : View.GONE);
        binding.btnEditar.setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(
                R.id.action_asientoDetalle_to_registroAsiento,
                RegistroAsientoFragment.argumentos(item.asiento.getIdObra(), item.asiento.getLocalId(), 0)));
    }

    private void renderDatos(AsientoEntity a) {
        LinearLayout c = binding.contenedorDatos;
        c.removeAllViews();
        agregarDato(c, R.string.dato_frente, a.getFrenteNombre());
        agregarDato(c, R.string.dato_autor, a.getUsuarioNombre());
        agregarDato(c, R.string.dato_fecha_captura, FechaUtils.formatoFechaHora(a.getFechaCaptura()));
        if (a.getFechaRegistro() != null) {
            agregarDato(c, R.string.dato_fecha_registro, FechaUtils.formatoFechaHora(a.getFechaRegistro()));
        }
        if (a.getFechaLimiteAbsolucion() != null) {
            agregarDato(c, R.string.dato_fecha_limite, FechaUtils.formatoFechaHora(a.getFechaLimiteAbsolucion()));
        }
        if (a.getLatRegistro() != null && a.getLonRegistro() != null) {
            String ubicacion = String.format(Locale.US, "%.6f, %.6f", a.getLatRegistro(), a.getLonRegistro());
            if (a.getPrecisionM() != null) {
                ubicacion = getString(R.string.dato_ubicacion_valor, ubicacion, a.getPrecisionM());
            }
            agregarDato(c, R.string.dato_ubicacion, ubicacion);
        }
        if (a.getIdAsientoReferencia() != null) {
            agregarDato(c, R.string.dato_referencia, correlativoReferencia != null
                    ? AsientoUi.numero(requireContext(), correlativoReferencia)
                    : getString(R.string.dato_referencia_valor, a.getIdAsientoReferencia()));
        }
        if (EstadoAsiento.CERRADO.name().equals(a.getEstado())) {
            agregarDato(c, R.string.dato_tipo_cierre, etiquetaRespuesta(a.getTipoCierre()));
            if (a.getFechaFormalizacion() != null) {
                agregarDato(c, R.string.dato_fecha_formalizacion, FechaUtils.formatoFechaHora(a.getFechaFormalizacion()));
            }
            if (a.getHashContenido() != null) {
                String hash = a.getHashContenido();
                agregarDato(c, R.string.dato_hash, hash.length() > 16 ? hash.substring(0, 16) + "…" : hash);
            }
            agregarDato(c, R.string.dato_token, a.getTokenVerificacion());
        }
    }

    private void agregarDato(LinearLayout contenedor, int etiqueta, @Nullable String valor) {
        if (valor == null || valor.trim().isEmpty()) return;
        ItemDatoBinding fila = ItemDatoBinding.inflate(getLayoutInflater(), contenedor, false);
        fila.tvEtiqueta.setText(etiqueta);
        fila.tvValor.setText(valor);
        contenedor.addView(fila.getRoot());
    }

    // ------------------------------------------------------------------ Acciones (sección 5.2)

    private void renderAcciones(@Nullable AsientoConEnvio item) {
        if (binding == null) return;
        LinearLayout barra = binding.barraAcciones;
        barra.removeAllViews();
        List<AccionAsiento> acciones = viewModel.getAcciones(item);
        // Supervisor ante un observado sin subsanación: en lugar de «Absolver», se explica qué falta.
        boolean esperando = acciones.isEmpty() && viewModel.getRol() == Rol.SUPERVISOR
                && viewModel.esObraVigente() && viewModel.esperaSubsanacion(item);
        barra.setVisibility(acciones.isEmpty() && !esperando ? View.GONE : View.VISIBLE);
        if (esperando) {
            TextView nota = new TextView(requireContext());
            nota.setText(R.string.detalle_espera_subsanacion);
            androidx.core.widget.TextViewCompat.setTextAppearance(nota, R.style.TextAppearance_SiteLog_Interfaz);
            nota.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary));
            barra.addView(nota, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            return;
        }
        boolean procesando = Boolean.TRUE.equals(viewModel.getProcesando().getValue());

        for (int i = 0; i < acciones.size(); i++) {
            AccionAsiento accion = acciones.get(i);
            boolean principal = i == acciones.size() - 1;
            MaterialButton boton = new MaterialButton(requireContext(), null, principal
                    ? com.google.android.material.R.attr.materialButtonStyle
                    : com.google.android.material.R.attr.materialButtonOutlinedStyle);
            boton.setText(accion.titulo);
            boton.setAllCaps(false);
            boton.setEnabled(!procesando);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginStart(getResources().getDimensionPixelSize(R.dimen.espacio_s));
            boton.setLayoutParams(lp);
            boton.setOnClickListener(v -> onAccion(accion, item));
            barra.addView(boton);
        }
    }

    private void onAccion(AccionAsiento accion, AsientoConEnvio item) {
        if (accion == AccionAsiento.REPORTAR_INCIDENCIA) {
            Integer idServidor = item.asiento.getIdServidor();
            if (idServidor == null) return;
            NavHostFragment.findNavController(this).navigate(R.id.action_asientoDetalle_to_registroIncidencia,
                    RegistroIncidenciaFragment.argumentos(idServidor, item.asiento.getIdObra(),
                            AsientoUi.numero(requireContext(), item.asiento.getNumeroCorrelativo())));
            return;
        }
        if (accion == AccionAsiento.SUBSANAR) {
            // Subsanación: asiento NUEVO que referencia al observado (el observado no se edita).
            Integer idServidor = item.asiento.getIdServidor();
            if (idServidor == null) return;
            NavHostFragment.findNavController(this).navigate(R.id.action_asientoDetalle_to_registroAsiento,
                    RegistroAsientoFragment.argumentos(item.asiento.getIdObra(), 0, idServidor));
            return;
        }
        DialogComentarioBinding d = DialogComentarioBinding.inflate(getLayoutInflater());
        d.tilComentario.setHint(accion.hint);
        // Respuestas: hasta 1000 caracteres con contador; observar y absolver exigen al menos 5.
        d.tilComentario.setCounterEnabled(true);
        d.tilComentario.setCounterMaxLength(ReglasTexto.COMENTARIO_MAX);
        d.etComentario.setFilters(new android.text.InputFilter[]{
                new android.text.InputFilter.LengthFilter(ReglasTexto.COMENTARIO_MAX)});
        // El error «obligatorio» desaparece apenas se escribe.
        AlCambiarTexto.en(d.etComentario, () -> d.tilComentario.setError(null));
        AlertDialog dialogo = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(accion.titulo)
                .setMessage(getString(R.string.detalle_accion_confirmar,
                        AsientoUi.numero(requireContext(), item.asiento.getNumeroCorrelativo())))
                .setView(d.getRoot())
                .setPositiveButton(accion.titulo, null)
                .setNegativeButton(R.string.accion_cancelar, null)
                .create();
        dialogo.setOnShowListener(x -> dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String texto = String.valueOf(d.etComentario.getText()).trim();
            if (accion.textoObligatorio && texto.isEmpty()) {
                d.tilComentario.setError(getString(R.string.detalle_texto_obligatorio));
                return;
            }
            if (accion.textoObligatorio && texto.length() < ReglasTexto.COMENTARIO_MIN) {
                d.tilComentario.setError(getString(R.string.detalle_texto_corto, ReglasTexto.COMENTARIO_MIN));
                return;
            }
            viewModel.ejecutarAccion(accion, texto.isEmpty() ? null : texto);
            dialogo.dismiss();
        }));
        dialogo.show();
    }

    private void confirmarEliminar() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.detalle_eliminar_titulo)
                .setMessage(R.string.detalle_eliminar_mensaje)
                .setPositiveButton(R.string.detalle_eliminar, (dlg, w) -> viewModel.eliminarBorrador())
                .setNegativeButton(R.string.accion_cancelar, null)
                .show();
    }

    // ------------------------------------------------------------------ Incidencias (Módulo 4)

    private void renderIncidencias(@Nullable List<IncidenciaConEnvio> incidencias) {
        LinearLayout c = binding.contenedorIncidencias;
        c.removeAllViews();
        boolean hay = incidencias != null && !incidencias.isEmpty();
        binding.tvTituloIncidencias.setVisibility(hay ? View.VISIBLE : View.GONE);
        if (!hay) return;
        boolean procesando = Boolean.TRUE.equals(viewModel.getProcesando().getValue());
        for (IncidenciaConEnvio item : incidencias) {
            c.addView(crearTarjetaIncidencia(c, item, procesando));
        }
    }

    private View crearTarjetaIncidencia(LinearLayout padre, IncidenciaConEnvio item, boolean procesando) {
        ItemIncidenciaBinding t = ItemIncidenciaBinding.inflate(getLayoutInflater(), padre, false);
        IncidenciaEntity inc = item.incidencia;

        TipoIncidencia tipo = TipoIncidencia.desdeApi(inc.getTipoIncidencia());
        t.tvTipo.setText(tipo != null ? getString(tipo.getEtiqueta()) : inc.getTipoIncidencia());
        t.tvDescripcion.setText(inc.getDescripcion());
        t.tvImpacto.setText(getString(R.string.incidencia_impacto_valor, inc.getImpactoContractual()));
        long fecha = inc.getFechaRegistro() != null ? inc.getFechaRegistro() : inc.getFechaCaptura();
        t.tvPie.setText(getString(R.string.asiento_meta, FechaUtils.formatoFechaHora(fecha),
                inc.getUsuarioNombre() != null ? inc.getUsuarioNombre() : getString(R.string.asiento_autor_yo)));

        // Estado propio de la incidencia, o estado de envío si aún no existe en el servidor.
        EstadoIncidencia estado = EstadoIncidencia.desdeApi(inc.getEstado());
        if (estado != null) {
            int color = ContextCompat.getColor(requireContext(), estado.getColor());
            t.chipEstado.setText(estado.getEtiqueta());
            t.chipEstado.setTextColor(color);
            t.chipEstado.setChipStrokeColor(android.content.res.ColorStateList.valueOf(color));
        } else {
            t.chipEstado.setVisibility(View.GONE);
        }
        if (item.esLocal()) {
            boolean rechazada = item.getEstadoSync() == EstadoSync.RECHAZADO;
            t.tvEnvio.setVisibility(View.VISIBLE);
            t.tvEnvio.setText(rechazada
                    ? getString(R.string.incidencia_envio_rechazado,
                            item.ultimoError != null ? item.ultimoError : getString(R.string.error_desconocido))
                    : getString(R.string.envio_pendiente));
            t.tvEnvio.setTextColor(ContextCompat.getColor(requireContext(),
                    rechazada ? R.color.plazo_vencido : R.color.estado_observado));
            t.btnDescartar.setVisibility(rechazada ? View.VISIBLE : View.GONE);
            t.btnDescartar.setOnClickListener(v -> viewModel.descartarIncidencia(item));
        }

        // Evidencia: foto local (pendiente) o la del servidor con su SHA-256.
        List<EvidenciaResponse> evidencias = IncidenciaMapper.evidencias(inc.getEvidenciasJson());
        Object fuente = null;
        String rutaLocal = null;
        int idEvidencia = 0;
        if (!evidencias.isEmpty()) {
            EvidenciaResponse e = evidencias.get(0);
            idEvidencia = e.id;
            fuente = RecursosProtegidos.fotoEvidencia(requireContext(), e.id);
            String hash = e.hashSha256 != null && e.hashSha256.length() > 16
                    ? e.hashSha256.substring(0, 16) + "…" : e.hashSha256;
            t.tvHash.setVisibility(View.VISIBLE);
            t.tvHash.setText(getString(R.string.incidencia_hash, hash,
                    android.text.format.Formatter.formatShortFileSize(requireContext(), e.tamanoBytes)));
        } else if (inc.getRutaFotoLocal() != null && new java.io.File(inc.getRutaFotoLocal()).exists()) {
            rutaLocal = inc.getRutaFotoLocal();
            fuente = new java.io.File(rutaLocal);
        }
        if (fuente != null) {
            final String ruta = rutaLocal;
            final int id = idEvidencia;
            t.ivEvidencia.setVisibility(View.VISIBLE);
            Glide.with(this).load(fuente).centerCrop().into(t.ivEvidencia);
            // Al tocarla: pantalla completa con zoom.
            t.ivEvidencia.setOnClickListener(v ->
                    FotoCompletaDialogFragment.mostrar(getChildFragmentManager(), ruta, id));
        }

        // Supervisor: avanza el ciclo ABIERTA → EN_ATENCION → RESUELTA.
        EstadoIncidencia siguiente = estado != null ? estado.siguiente() : null;
        if (viewModel.puedeGestionarIncidencias() && siguiente != null && !item.esLocal()) {
            t.btnAvanzar.setVisibility(View.VISIBLE);
            t.btnAvanzar.setEnabled(!procesando);
            t.btnAvanzar.setText(getString(R.string.incidencia_pasar_a, getString(siguiente.getEtiqueta())));
            t.btnAvanzar.setOnClickListener(v -> {
                if (siguiente == EstadoIncidencia.RESUELTA) confirmarResolucion(item);
                else viewModel.avanzarIncidencia(item);
            });
        }
        return t.getRoot();
    }

    /** Al resolver, el Supervisor puede dejar el impacto contractual evaluado (reemplaza «Por evaluar»). */
    private void confirmarResolucion(@NonNull IncidenciaConEnvio item) {
        DialogComentarioBinding d = DialogComentarioBinding.inflate(getLayoutInflater());
        d.tilComentario.setHint(getString(R.string.incidencia_impacto_evaluado));
        d.tilComentario.setHelperText(getString(R.string.incidencia_impacto_evaluado_ayuda));
        String actual = item.incidencia.getImpactoContractual();
        if (!actual.isEmpty() && !actual.equalsIgnoreCase(getString(R.string.incidencia_impacto_por_evaluar))) {
            d.etComentario.setText(actual);
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.incidencia_resolver_titulo)
                .setView(d.getRoot())
                .setPositiveButton(R.string.incidencia_resolver_confirmar, (dlg, w) -> viewModel.avanzarIncidencia(item,
                        d.etComentario.getText() != null ? d.etComentario.getText().toString() : null))
                .setNegativeButton(R.string.accion_cancelar, null)
                .show();
    }

    // ------------------------------------------------------------------ Datos del servidor

    private void renderRemoto(@Nullable Resource<DetalleAsiento> r) {
        if (r == null) return;
        boolean cargando = r.isLoading();
        binding.pbProcesando.setVisibility(cargando || Boolean.TRUE.equals(viewModel.getProcesando().getValue())
                ? View.VISIBLE : View.GONE);

        if (r.status == Resource.Status.ERROR && r.error != null) {
            binding.tvRemotoEstado.setVisibility(View.VISIBLE);
            binding.btnReintentarRemoto.setVisibility(View.VISIBLE);
            binding.tvRemotoEstado.setText(r.error.esDeConectividad()
                    ? getString(R.string.detalle_remoto_sin_conexion)
                    : ApiErrorMapper.mensajeParaUsuario(requireContext(), r.error));
            return;
        }
        binding.tvRemotoEstado.setVisibility(View.GONE);
        binding.btnReintentarRemoto.setVisibility(View.GONE);
        if (r.status != Resource.Status.SUCCESS || r.data == null) return;

        AsientoResponse a = r.data.asiento;
        // Con el detalle ya se sabe si el observado tiene subsanación: se recalculan las acciones.
        renderAcciones(viewModel.getAsiento().getValue());
        renderRespuestas(a.respuestas);
        renderVinculados(a.asientosVinculados);
        renderHistorial(r.data.historial);
    }

    private void renderRespuestas(@Nullable List<RespuestaResponse> respuestas) {
        LinearLayout c = binding.contenedorRespuestas;
        c.removeAllViews();
        boolean hay = respuestas != null && !respuestas.isEmpty();
        binding.tvTituloRespuestas.setVisibility(hay ? View.VISIBLE : View.GONE);
        if (!hay) return;
        for (RespuestaResponse resp : respuestas) {
            agregarTarjeta(c, etiquetaRespuesta(resp.tipoRespuesta), resp.descripcion,
                    pie(resp.usuarioNombre, resp.fechaRespuesta));
        }
    }

    private void renderVinculados(@Nullable List<AsientoVinculadoResponse> vinculados) {
        LinearLayout c = binding.contenedorVinculados;
        c.removeAllViews();
        boolean hay = vinculados != null && !vinculados.isEmpty();
        binding.tvTituloVinculados.setVisibility(hay ? View.VISIBLE : View.GONE);
        if (!hay) return;
        for (AsientoVinculadoResponse v : vinculados) {
            agregarTarjeta(c,
                    getString(R.string.detalle_vinculado_encabezado,
                            AsientoUi.numero(requireContext(), v.numeroCorrelativo),
                            AsientoUi.tipo(requireContext(), v.tipo)),
                    v.titulo, estadoLegible(v.estado));
        }
    }

    private void renderHistorial(@Nullable List<HistorialResponse> historial) {
        LinearLayout c = binding.contenedorHistorial;
        c.removeAllViews();
        boolean hay = historial != null && !historial.isEmpty();
        binding.tvTituloHistorial.setVisibility(hay ? View.VISIBLE : View.GONE);
        if (!hay) return;
        for (HistorialResponse h : historial) {
            String encabezado = h.estadoAnterior != null
                    ? getString(R.string.detalle_transicion, estadoLegible(h.estadoAnterior), estadoLegible(h.estadoNuevo))
                    : estadoLegible(h.estadoNuevo);
            agregarTarjeta(c, encabezado, h.comentario, pie(h.usuarioNombre, h.fecha));
        }
    }

    private void agregarTarjeta(LinearLayout contenedor, String encabezado, @Nullable String texto, String pie) {
        ItemRespuestaBinding t = ItemRespuestaBinding.inflate(getLayoutInflater(), contenedor, false);
        t.tvEncabezado.setText(encabezado);
        t.tvTexto.setText(texto);
        t.tvTexto.setVisibility(texto == null || texto.trim().isEmpty() ? View.GONE : View.VISIBLE);
        t.tvPie.setText(pie);
        contenedor.addView(t.getRoot());
    }

    private String pie(@Nullable String autor, @Nullable String fechaIso) {
        Long fecha = FechaUtils.isoAEpoch(fechaIso);
        String f = fecha != null ? FechaUtils.formatoFechaHora(fecha) : "";
        if (autor == null) return f;
        return getString(R.string.asiento_meta, f, autor);
    }

    private String etiquetaRespuesta(@Nullable String tipo) {
        return AsientoUi.tipoRespuesta(requireContext(), tipo);
    }

    private String estadoLegible(@Nullable String estadoApi) {
        EstadoAsiento e = EstadoAsiento.desdeApi(estadoApi);
        return e != null ? getString(e.getEtiqueta()) : (estadoApi != null ? estadoApi : "");
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
