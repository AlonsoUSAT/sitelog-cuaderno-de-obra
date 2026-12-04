package pe.edu.usat.sitelog.ui.ficha;

import android.content.Context;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;

import pe.edu.usat.sitelog.R;
import pe.edu.usat.sitelog.data.remote.api.RecursosProtegidos;
import pe.edu.usat.sitelog.databinding.FragmentFichaBinding;

/**
 * Ficha imprimible de un asiento CERRADO con su código QR (sección 9.2). La genera el servidor
 * (GET /asientos/{id}/ficha); la app la muestra y permite imprimirla o guardarla como PDF.
 */
public class FichaFragment extends Fragment {

    public static final String ARG_ID_ASIENTO = "idAsientoServidor";
    public static final String ARG_NUMERO = "numeroAsiento";
    /** Documento protegido con JWT distinto de la ficha (p. ej. el reporte de la obra). */
    public static final String ARG_URL = "urlDocumento";
    public static final String ARG_TITULO = "tituloDocumento";

    private FragmentFichaBinding binding;
    private boolean cargada;

    public static Bundle argumentos(int idAsientoServidor, @NonNull String numeroAsiento) {
        Bundle args = new Bundle();
        args.putInt(ARG_ID_ASIENTO, idAsientoServidor);
        args.putString(ARG_NUMERO, numeroAsiento);
        return args;
    }

    /** Abre cualquier documento HTML protegido con JWT (reporte de obra) con la misma vista e impresión. */
    public static Bundle argumentosDocumento(@NonNull String url, @NonNull String titulo) {
        Bundle args = new Bundle();
        args.putString(ARG_URL, url);
        args.putString(ARG_TITULO, titulo);
        return args;
    }

    @NonNull
    private String urlDocumento() {
        String url = requireArguments().getString(ARG_URL, "");
        return url.isEmpty() ? RecursosProtegidos.urlFicha(requireArguments().getInt(ARG_ID_ASIENTO)) : url;
    }

    @NonNull
    private String tituloDocumento() {
        String titulo = requireArguments().getString(ARG_TITULO, "");
        return titulo.isEmpty()
                ? getString(R.string.ficha_nombre_documento, requireArguments().getString(ARG_NUMERO, ""))
                : titulo;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentFichaBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // Documento distinto de la ficha (reporte de obra): su título va en la ActionBar, que es donde
        // Navigation pone el de cada pantalla (Activity.setTitle no lo reemplazaría).
        if (!requireArguments().getString(ARG_TITULO, "").isEmpty()
                && requireActivity() instanceof androidx.appcompat.app.AppCompatActivity) {
            androidx.appcompat.app.ActionBar barra =
                    ((androidx.appcompat.app.AppCompatActivity) requireActivity()).getSupportActionBar();
            if (barra != null) barra.setTitle(tituloDocumento());
        }

        WebView web = binding.webFicha;
        web.getSettings().setJavaScriptEnabled(false); // la ficha es HTML estático con el QR en SVG
        web.getSettings().setLoadWithOverviewMode(true);
        web.getSettings().setUseWideViewPort(true);
        web.getSettings().setBuiltInZoomControls(true);
        web.getSettings().setDisplayZoomControls(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                if (binding == null) return;
                binding.pbCargando.setVisibility(View.GONE);
                cargada = true;
                requireActivity().invalidateOptionsMenu();
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
                if (req.isForMainFrame()) mostrarError(getString(R.string.error_sin_conexion));
            }

            @Override
            public void onReceivedHttpError(WebView v, WebResourceRequest req, WebResourceResponse resp) {
                if (req.isForMainFrame()) {
                    mostrarError(getString(R.string.ficha_error_http, resp.getStatusCode()));
                }
            }
        });
        binding.btnReintentar.setOnClickListener(v -> cargar());
        cargar();

        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
                inflater.inflate(R.menu.menu_ficha, menu);
            }

            @Override
            public void onPrepareMenu(@NonNull Menu menu) {
                MenuItem imprimir = menu.findItem(R.id.action_imprimir);
                if (imprimir != null) imprimir.setEnabled(cargada);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                if (item.getItemId() == R.id.action_imprimir) {
                    imprimir();
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    private void cargar() {
        cargada = false;
        binding.grupoError.setVisibility(View.GONE);
        binding.webFicha.setVisibility(View.VISIBLE);
        binding.pbCargando.setVisibility(View.VISIBLE);
        binding.webFicha.loadUrl(urlDocumento(),
                RecursosProtegidos.cabecerasAutenticadas(requireContext()));
    }

    private void mostrarError(@NonNull String mensaje) {
        if (binding == null) return;
        cargada = false;
        binding.pbCargando.setVisibility(View.GONE);
        binding.webFicha.setVisibility(View.GONE);
        binding.grupoError.setVisibility(View.VISIBLE);
        binding.tvError.setText(mensaje);
    }

    /** Imprime la ficha o la guarda como PDF con el servicio de impresión de Android. */
    private void imprimir() {
        PrintManager print = (PrintManager) requireContext().getSystemService(Context.PRINT_SERVICE);
        if (print == null) return;
        String nombre = tituloDocumento();
        PrintDocumentAdapter adapter = binding.webFicha.createPrintDocumentAdapter(nombre);
        print.print(nombre, adapter, new PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .build());
    }

    @Override
    public void onDestroyView() {
        binding.webFicha.destroy();
        super.onDestroyView();
        binding = null;
    }
}
