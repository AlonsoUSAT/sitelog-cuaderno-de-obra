package pe.edu.usat.sitelog;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavGraph;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import pe.edu.usat.sitelog.sharedpreferences.BienvenidaPreferences;
import pe.edu.usat.sitelog.databinding.ActivityMainBinding;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.fcm.DeepLinkAsiento;
import pe.edu.usat.sitelog.fcm.NotificacionesHelper;
import pe.edu.usat.sitelog.sharedpreferences.AparienciaPreferences;
import pe.edu.usat.sitelog.data.remote.ServidorMonitor;
import pe.edu.usat.sitelog.data.repository.AsientoRepository;
import pe.edu.usat.sitelog.ui.asiento.detalle.AsientoDetalleFragment;
import pe.edu.usat.sitelog.ui.obradetalle.ObraDetalleFragment;
import pe.edu.usat.sitelog.ui.main.MainViewModel;
import pe.edu.usat.sitelog.util.NombreUsuario;

/**
 * Única Activity de la app: contiene la Toolbar y el NavHostFragment.
 * Las pantallas son Fragments gestionados por Navigation Component.
 */
public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    /** Último estado conocido de la conexión con el servidor y pantalla actual (aviso de conexión). */
    private boolean servidorDisponible = true;
    private int destinoActual;
    private MainViewModel viewModel;
    private NavController navController;
    private AppBarConfiguration appBarConfig;
    private boolean permisoNotificacionesSolicitado;
    private int insetSuperior;

    private final ActivityResultLauncher<String> permisoNotificaciones = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), concedido -> {
                if (!concedido) {
                    Snackbar.make(binding.coordinator, R.string.notif_permiso_denegado, Snackbar.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Edge-to-edge igual en todas las versiones (en Android 15+ es obligatorio): la app dibuja
        // detrás de las barras del sistema y aquí se reserva su espacio con los insets.
        AparienciaPreferences.aplicar(this); // tema elegido en Perfil (Claro / Oscuro / Sistema)
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        // El fondo degradado se vuelve a resolver con el tema actual: si el modo oscuro del sistema cambia
        // con la app abierta, no queda el fondo claro de antes detrás de las tarjetas oscuras.
        getWindow().setBackgroundDrawable(ContextCompat.getDrawable(this, R.drawable.bg_ventana));
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        aplicarInsetsSistema();
        setSupportActionBar(binding.toolbar);

        viewModel = new ViewModelProvider(this).get(MainViewModel.class);
        configurarNavegacion();

        // Conexión con el servidor: el aviso aparece y desaparece solo (red del celular, latido a la
        // API cada 10 s —3 s sin conexión— y el resultado de cada petición), sin actualizar la pantalla.
        ServidorMonitor.getInstance(this).observe(this, this::onConexionServidor);
        // Tocar el aviso reintenta en el acto (sirve en pantallas sin «deslizar para actualizar», como Perfil).
        binding.tvAvisoServidor.setOnClickListener(v -> {
            if (!servidorDisponible) ServidorMonitor.getInstance(this).comprobarAhora();
        });

        // Mantiene activo el conteo de borradores para advertir al cerrar sesión.
        viewModel.getBorradores().observe(this, n -> { });
        // «Cerrar sesión» de Perfil llega como evento del ViewModel compartido.
        viewModel.getCierreSolicitado().observe(this, e -> {
            if (e.consumir() != null) confirmarCierreSesion();
        });
        // Número de la pestaña «Pendientes».
        viewModel.getCantidadPendientes().observe(this, this::mostrarBadgePendientes);
        viewModel.getSesionExpirada().observe(this, evento -> {
            if (evento.consumir() != null) {
                viewModel.onSesionExpirada();
                volverAlLogin();
                Snackbar.make(binding.coordinator, R.string.sesion_expirada, Snackbar.LENGTH_LONG).show();
            }
        });

        // Módulo 8: canal de notificaciones y deep link desde FCM (reto R4).
        NotificacionesHelper.crearCanales(this);
        viewModel.getDestinoDeepLink().observe(this, e -> {
            AsientoRepository.DestinoDeepLink d = e.consumir();
            if (d != null) abrirDestino(d);
        });
        viewModel.getErrorDeepLink().observe(this, e -> {
            if (e.consumir() != null) {
                Snackbar.make(binding.coordinator, R.string.notif_asiento_no_disponible, Snackbar.LENGTH_LONG).show();
            }
        });
        if (savedInstanceState == null) procesarIntent(getIntent());
    }

    /**
     * Evita que la Toolbar quede debajo de la hora/batería (barra de estado) y el contenido debajo
     * de la barra de navegación o del teclado. La barra de estado toma el color de la Toolbar.
     */
    private void aplicarInsetsSistema() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (raiz, insets) -> {
            Insets barras = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets teclado = insets.getInsets(WindowInsetsCompat.Type.ime());
            insetSuperior = barras.top;
            raiz.setPadding(barras.left, 0, barras.right, Math.max(barras.bottom, teclado.bottom));
            actualizarInsetSuperior();
            return WindowInsetsCompat.CONSUMED;
        });
    }

    /** Con Toolbar visible el espacio superior lo ocupa ella; en el Login (sin Toolbar), el contenido. */
    private void actualizarInsetSuperior() {
        boolean appBarVisible = binding.appBar.getVisibility() == View.VISIBLE;
        binding.appBar.setPadding(0, appBarVisible ? insetSuperior : 0, 0, 0);
        binding.navHostFragment.setPadding(0, appBarVisible ? 0 : insetSuperior, 0, 0);
    }

    /** La app ya estaba abierta (launchMode singleTop) y se tocó una notificación. */
    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        procesarIntent(intent);
    }

    /** Lee el id_asiento que FCM deja en los extras (en primer o segundo plano). */
    private void procesarIntent(@Nullable Intent intent) {
        if (intent == null) return;
        Integer id = DeepLinkAsiento.idAsiento(intent.getStringExtra(DeepLinkAsiento.EXTRA_ID_ASIENTO));
        if (id == null) return;
        intent.removeExtra(DeepLinkAsiento.EXTRA_ID_ASIENTO); // no repetir al recrear la Activity
        viewModel.abrirAsientoDesdeNotificacion(id);
    }

    /**
     * Abre el detalle de la obra y, encima, el del asiento: así «Atrás» vuelve a la obra y las
     * pantallas que regresan al detalle de obra (formularios) funcionan igual que en la navegación normal.
     */
    private void abrirDestino(@NonNull AsientoRepository.DestinoDeepLink d) {
        NavOptions alObras = new NavOptions.Builder().setPopUpTo(R.id.obrasFragment, false).build();
        navController.navigate(R.id.obraDetalleFragment,
                ObraDetalleFragment.argumentos(d.idObra, d.codigoObra), alObras);
        navController.navigate(R.id.asientoDetalleFragment, AsientoDetalleFragment.argumentos(d.asientoLocalId));
    }

    /** Android 13+: el permiso de notificaciones se pide una vez, con sesión iniciada. */
    private void solicitarPermisoNotificaciones() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || permisoNotificacionesSolicitado) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        permisoNotificacionesSolicitado = true;
        permisoNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS);
    }

    private void configurarNavegacion() {
        NavHostFragment navHost = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.navHostFragment);
        if (navHost == null) throw new IllegalStateException("NavHostFragment no encontrado");
        navController = navHost.getNavController();

        NavGraph grafo = navController.getNavInflater().inflate(R.navigation.nav_graph);
        // Con sesión: Mis obras. Sin sesión: la bienvenida la primera vez y después el Login.
        int inicio = viewModel.haySesionActiva() ? R.id.obrasFragment
                : (BienvenidaPreferences.yaSeMostro(this) ? R.id.loginFragment : R.id.bienvenidaFragment);
        grafo.setStartDestination(inicio);
        navController.setGraph(grafo);

        // Las pestañas de la barra inferior son pantallas principales: sin flecha «Atrás».
        appBarConfig = new AppBarConfiguration.Builder(R.id.bienvenidaFragment, R.id.loginFragment,
                R.id.obrasFragment, R.id.pendientesFragment, R.id.panelSupervisionFragment,
                R.id.perfilFragment).build();
        // La Toolbar es la ActionBar (setSupportActionBar): el título se pone a través de ella. Con
        // setupWithNavController(toolbar) el título se escribía directo en la Toolbar y, al girar la
        // pantalla, la ActionBar lo reemplazaba por el nombre de la app («SiteLog»).
        NavigationUI.setupActionBarWithNavController(this, navController, appBarConfig);
        NavigationUI.setupWithNavController(binding.bottomNav, navController);
        navController.addOnDestinationChangedListener((controller, destino, args) -> onDestinoCambiado(destino));
    }

    /** Cambió la conexión con el servidor: aviso de caída o, por un momento, de conexión restablecida. */
    private void onConexionServidor(@Nullable Boolean disponible) {
        boolean ahora = !Boolean.FALSE.equals(disponible);
        boolean volvio = ahora && !servidorDisponible;
        servidorDisponible = ahora;
        binding.tvAvisoServidor.removeCallbacks(ocultarAvisoServidor);
        if (volvio) {
            mostrarAvisoServidor(R.string.aviso_servidor_vuelve, R.color.aviso_conectado_fondo,
                    R.color.aviso_conectado_texto, R.drawable.ic_sync);
            binding.tvAvisoServidor.postDelayed(ocultarAvisoServidor, 2500);
        } else {
            actualizarAvisoServidor();
        }
    }

    private final Runnable ocultarAvisoServidor = () -> actualizarAvisoServidor();

    /**
     * Sin conexión se muestra en todas las pantallas menos la bienvenida y las que ya tienen su propio
     * aviso con datos guardados y pendientes (lista de obras y detalle de la obra).
     */
    private void actualizarAvisoServidor() {
        boolean pantallaConAvisoPropio = destinoActual == R.id.obrasFragment
                || destinoActual == R.id.obraDetalleFragment || destinoActual == R.id.bienvenidaFragment;
        if (!servidorDisponible && !pantallaConAvisoPropio) {
            // Solo los asientos e incidencias se guardan sin conexión: el Administrador no registra ninguno,
            // así que a él no se le promete que «se guarda en el celular».
            Rol rol = viewModel.getRol();
            int texto = rol == Rol.ADMINISTRADOR ? R.string.aviso_servidor_caido_solo_lectura
                    : rol == Rol.SUPERVISOR ? R.string.aviso_servidor_caido_supervisor
                    : R.string.aviso_servidor_caido;
            mostrarAvisoServidor(texto, R.color.aviso_sin_conexion_fondo,
                    R.color.aviso_sin_conexion_texto, R.drawable.ic_cloud_off);
        } else {
            binding.tvAvisoServidor.setVisibility(View.GONE);
        }
    }

    private void mostrarAvisoServidor(int texto, int fondo, int colorTexto, int icono) {
        int color = androidx.core.content.ContextCompat.getColor(this, colorTexto);
        binding.tvAvisoServidor.setText(texto);
        binding.tvAvisoServidor.setTextColor(color);
        binding.tvAvisoServidor.setBackgroundResource(fondo);
        binding.tvAvisoServidor.setCompoundDrawablesRelativeWithIntrinsicBounds(icono, 0, 0, 0);
        androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(binding.tvAvisoServidor,
                android.content.res.ColorStateList.valueOf(color));
        binding.tvAvisoServidor.setVisibility(View.VISIBLE);
    }

    private void onDestinoCambiado(@NonNull NavDestination destino) {
        destinoActual = destino.getId();
        actualizarAvisoServidor();
        // Bienvenida y Login: pantalla completa, sin barra superior ni inferior.
        boolean esLogin = destino.getId() == R.id.loginFragment || destino.getId() == R.id.bienvenidaFragment;
        binding.appBar.setVisibility(esLogin ? View.GONE : View.VISIBLE);
        actualizarInsetSuperior();
        Rol rol = viewModel.getRol();
        if (!esLogin) {
            String etiquetaRol = rol != null ? getString(rol.getEtiqueta()) : "";
            if (getSupportActionBar() != null) {
                getSupportActionBar().setSubtitle(getString(R.string.toolbar_usuario_rol,
                        NombreUsuario.sinRolAlFinal(viewModel.getNombreUsuario()), etiquetaRol));
                // El Administrador ve todas las obras, no solo «las suyas».
                if (destino.getId() == R.id.obrasFragment && rol == Rol.ADMINISTRADOR) {
                    getSupportActionBar().setTitle(R.string.obras_titulo_admin);
                }
            }
        }
        // Barra inferior: solo en las pestañas (no en Login, detalles ni formularios).
        boolean pestana = !esLogin && esPestana(destino.getId());
        binding.bottomNav.setVisibility(pestana ? View.VISIBLE : View.GONE);
        // Título centrado en las pestañas (como la referencia); en los detalles, con flecha «Atrás» y
        // varias acciones a la derecha, va a la izquierda para que no se corte.
        binding.toolbar.setTitleCentered(pestana);
        binding.toolbar.setSubtitleCentered(pestana);
        // «Panel» solo para Supervisor y Administrador (navegación por rol, Módulo 1).
        binding.bottomNav.getMenu().findItem(R.id.panelSupervisionFragment)
                .setVisible(rol == Rol.SUPERVISOR || rol == Rol.ADMINISTRADOR);
        if (destino.getId() == R.id.obrasFragment) {
            solicitarPermisoNotificaciones();
            viewModel.procesarDeepLinkPendiente(); // notificación tocada antes de iniciar sesión
            viewModel.refrescarPendientesUnaVez(); // para que el número de «Pendientes» esté al día
        }
        invalidateOptionsMenu();
    }

    /** Flecha «Atrás» de la ActionBar: vuelve dentro del grafo de navegación. */
    @Override
    public boolean onSupportNavigateUp() {
        // En los formularios la flecha equivale a «Atrás», para que pregunte antes de descartar lo escrito.
        if (destinoActual == R.id.nuevaObraFragment || destinoActual == R.id.nuevoUsuarioFragment
                || destinoActual == R.id.registroAsientoFragment || destinoActual == R.id.registroIncidenciaFragment
                || destinoActual == R.id.asientoDetalleFragment) {
            getOnBackPressedDispatcher().onBackPressed();
            return true;
        }
        return (navController != null && NavigationUI.navigateUp(navController, appBarConfig))
                || super.onSupportNavigateUp();
    }

    private static boolean esPestana(int destinoId) {
        return destinoId == R.id.obrasFragment || destinoId == R.id.pendientesFragment
                || destinoId == R.id.panelSupervisionFragment || destinoId == R.id.perfilFragment;
    }

    private void mostrarBadgePendientes(@Nullable Integer cantidad) {
        int n = cantidad != null ? cantidad : 0;
        if (n > 0) {
            BadgeDrawable badge = binding.bottomNav.getOrCreateBadge(R.id.pendientesFragment);
            badge.setNumber(n);
            badge.setVisible(true);
        } else {
            binding.bottomNav.removeBadge(R.id.pendientesFragment);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        // Arriba solo queda «Verificar QR»; Panel y Cerrar sesión están en la barra inferior / Perfil.
        NavDestination actual = navController != null ? navController.getCurrentDestination() : null;
        boolean enLogin = actual == null || actual.getId() == R.id.loginFragment
                || actual.getId() == R.id.bienvenidaFragment;
        boolean enVerificacion = actual != null && actual.getId() == R.id.verificacionFragment;
        menu.findItem(R.id.action_verificar_qr).setVisible(!enLogin && !enVerificacion);
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_verificar_qr) {
            navController.navigate(R.id.action_global_verificacion);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /** Cierre de sesión pedido desde Perfil: advierte si hay borradores sin enviar. */
    private void confirmarCierreSesion() {
        Integer borradores = viewModel.getBorradores().getValue();
        String mensaje = getString(R.string.logout_mensaje);
        if (borradores != null && borradores > 0) {
            mensaje = getResources().getQuantityString(R.plurals.logout_borradores, borradores, borradores)
                    + "\n\n" + mensaje;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.logout_titulo)
                .setMessage(mensaje)
                .setPositiveButton(R.string.logout_confirmar, (dialog, which) -> {
                    viewModel.cerrarSesion();
                    volverAlLogin();
                })
                .setNegativeButton(R.string.accion_cancelar, null)
                .show();
    }

    private void volverAlLogin() {
        NavDestination actual = navController.getCurrentDestination();
        if (actual != null && actual.getId() == R.id.loginFragment) return;
        navController.navigate(R.id.action_global_login);
    }
}
