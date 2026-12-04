package pe.edu.usat.sitelog.ui.perfil;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import java.util.List;
import java.util.Locale;

import pe.edu.usat.sitelog.BuildConfig;
import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.ui.main.MainViewModel;
import pe.edu.usat.sitelog.data.model.ObraEntity;
import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.databinding.FragmentPerfilBinding;
import pe.edu.usat.sitelog.databinding.ItemDatoBinding;
import pe.edu.usat.sitelog.ui.common.BannerSync;

/** Pestaña «Perfil» de la barra inferior. Solo presentación. */
public class PerfilFragment extends Fragment {

    private FragmentPerfilBinding binding;
    private PerfilViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentPerfilBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(PerfilViewModel.class);

        mostrarUsuario();
        configurarTema();
        // El ViewModel de la Activity (compartido) recibe el pedido; la Activity confirma y cierra sesión.
        MainViewModel principal = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        binding.btnCerrarSesion.setOnClickListener(v -> principal.solicitarCierreSesion());
        // Administración de cuentas: solo el Administrador.
        boolean esAdmin = SessionManager.getInstance(requireContext()).getRol() == Rol.ADMINISTRADOR;
        binding.tvSeccionAdministracion.setVisibility(esAdmin ? View.VISIBLE : View.GONE);
        binding.btnUsuarios.setVisibility(esAdmin ? View.VISIBLE : View.GONE);
        binding.btnUsuarios.setOnClickListener(v -> androidx.navigation.fragment.NavHostFragment
                .findNavController(this).navigate(R.id.action_perfil_to_usuarios));
        binding.tvAcercaDe.setText(getString(R.string.perfil_acerca_de, BuildConfig.VERSION_NAME));

        viewModel.getObras().observe(getViewLifecycleOwner(), this::mostrarObras);
        viewModel.getPendientesEnvio().observe(getViewLifecycleOwner(), n -> mostrarSync());
        viewModel.getBorradores().observe(getViewLifecycleOwner(), n -> mostrarSync());
        viewModel.getSincronizando().observe(getViewLifecycleOwner(), s -> mostrarSync());
        viewModel.getUltimaSync().observe(getViewLifecycleOwner(), u -> mostrarSync());
        viewModel.getConexion().observe(getViewLifecycleOwner(), c -> mostrarSync());
    }

    private void mostrarUsuario() {
        String nombre = viewModel.getNombre();
        binding.tvNombre.setText(nombre);
        binding.tvIniciales.setText(iniciales(nombre));
        Rol rol = viewModel.getRol();
        binding.chipRol.setVisibility(rol != null ? View.VISIBLE : View.GONE);
        if (rol != null) binding.chipRol.setText(rol.getEtiqueta());
        mostrarOpcional(binding.tvCorreo, viewModel.getCorreo());
        String colegiatura = viewModel.getColegiatura();
        mostrarOpcional(binding.tvColegiatura,
                colegiatura.isEmpty() ? "" : getString(R.string.perfil_colegiatura, colegiatura));
    }

    private static void mostrarOpcional(@NonNull TextView tv, @NonNull String texto) {
        tv.setVisibility(texto.trim().isEmpty() ? View.GONE : View.VISIBLE);
        tv.setText(texto);
    }

    /** «Ing. Alonso Pérez (Residente)» → «AP»: se ignoran títulos y lo que va entre paréntesis. */
    @NonNull
    static String iniciales(@NonNull String nombre) {
        String limpio = nombre.replaceAll("\\(.*?\\)", " ").trim();
        StringBuilder sb = new StringBuilder();
        for (String parte : limpio.split("\\s+")) {
            if (parte.isEmpty() || parte.endsWith(".")) continue; // «Ing.», «Arq.», «Dr.»
            sb.append(Character.toUpperCase(parte.charAt(0)));
            if (sb.length() == 2) break;
        }
        return sb.length() > 0 ? sb.toString() : "?";
    }

    private void mostrarObras(@Nullable List<ObraEntity> obras) {
        if (binding == null) return;
        binding.contenedorObras.removeAllViews();
        if (obras == null || obras.isEmpty()) {
            ItemDatoBinding fila = ItemDatoBinding.inflate(getLayoutInflater(), binding.contenedorObras, false);
            fila.tvEtiqueta.setVisibility(View.GONE);
            fila.tvValor.setText(R.string.perfil_sin_obras);
            binding.contenedorObras.addView(fila.getRoot());
            return;
        }
        for (ObraEntity obra : obras) {
            ItemDatoBinding fila = ItemDatoBinding.inflate(getLayoutInflater(), binding.contenedorObras, false);
            fila.tvEtiqueta.setText(obra.getCodigoContrato());
            fila.tvEtiqueta.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary));
            fila.tvValor.setText(obra.getNombre());
            fila.tvValor.setTextIsSelectable(false);
            binding.contenedorObras.addView(fila.getRoot());
        }
    }

    private void mostrarSync() {
        if (binding == null) return;
        boolean conectado = Boolean.TRUE.equals(viewModel.getConexion().getValue());
        boolean enviando = Boolean.TRUE.equals(viewModel.getSincronizando().getValue());
        binding.tvConexion.setText(enviando ? R.string.perfil_sync_enviando
                : conectado ? R.string.perfil_sync_en_linea : R.string.perfil_sync_sin_conexion);
        binding.tvConexion.setTextColor(ContextCompat.getColor(requireContext(),
                conectado ? R.color.estado_cerrado : R.color.estado_observado));

        Integer pendientes = viewModel.getPendientesEnvio().getValue();
        Integer borradores = viewModel.getBorradores().getValue();
        binding.tvPendientesEnvio.setText(String.format(Locale.getDefault(), "%d", pendientes != null ? pendientes : 0));
        binding.tvBorradores.setText(String.format(Locale.getDefault(), "%d", borradores != null ? borradores : 0));

        String ultima = BannerSync.textoUltimaSync(requireContext(), viewModel.getUltimaSync().getValue());
        binding.tvUltimaSync.setText(ultima != null ? ultima : getString(R.string.perfil_sync_nunca));
    }

    private void configurarTema() {
        int modo = viewModel.getModoTema();
        int boton = modo == AppCompatDelegate.MODE_NIGHT_NO ? R.id.btnTemaClaro
                : modo == AppCompatDelegate.MODE_NIGHT_YES ? R.id.btnTemaOscuro : R.id.btnTemaSistema;
        binding.grupoTema.check(boton);
        binding.grupoTema.addOnButtonCheckedListener((grupo, id, marcado) -> {
            if (!marcado) return;
            if (id == R.id.btnTemaClaro) viewModel.setModoTema(AppCompatDelegate.MODE_NIGHT_NO);
            else if (id == R.id.btnTemaOscuro) viewModel.setModoTema(AppCompatDelegate.MODE_NIGHT_YES);
            else viewModel.setModoTema(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
