package pe.edu.usat.sitelog.data.repository;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

import pe.edu.usat.sitelog.data.model.Rol;
import pe.edu.usat.sitelog.data.remote.RetrofitClient;
import pe.edu.usat.sitelog.data.remote.api.ApiService;
import pe.edu.usat.sitelog.data.remote.dto.response.ApiResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.AsientoResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.KpisResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.ObraResponse;
import pe.edu.usat.sitelog.data.remote.error.ApiErrorMapper;
import pe.edu.usat.sitelog.data.remote.error.AppError;
import pe.edu.usat.sitelog.domain.IndicadoresPanel;
import pe.edu.usat.sitelog.sharedpreferences.KpiCache;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.util.AppExecutors;
import pe.edu.usat.sitelog.util.Resource;
import pe.edu.usat.sitelog.util.ResultCallback;
import retrofit2.Call;
import retrofit2.Response;

/**
 * Indicadores del Panel (Módulo 8). La base es {@code GET /supervision/kpis-contractuales}; los que ese
 * endpoint no trae se cuentan aquí con APIs que ya existen, según el rol:
 * Supervisor → {@code GET /obras} + {@code GET /obras/{id}/asientos}; Administrador → {@code GET /usuarios/residentes}
 * y {@code GET /usuarios/supervisores}.
 */
public class SupervisionRepository {

    private final ApiService api;
    private final KpiCache cache;
    private final SessionManager sesion;
    private final AppExecutors executors;

    public SupervisionRepository(@NonNull Context context) {
        this.api = RetrofitClient.getApiService(context);
        this.cache = KpiCache.getInstance(context);
        this.sesion = SessionManager.getInstance(context);
        this.executors = AppExecutors.getInstance();
    }

    /** Última copia guardada (puede mostrarse sin conexión). */
    @Nullable
    public KpiCache.Copia ultimaCopia() {
        return cache.leer();
    }

    /** Rol de la sesión: decide qué indicadores muestra el Panel. */
    @Nullable
    public Rol getRol() {
        return sesion.getRol();
    }

    public void refrescarKpis(@NonNull ResultCallback<KpiCache.Copia> callback) {
        callback.onResult(Resource.loading());
        executors.syncIO().execute(() -> {
            try {
                KpisResponse kpis = datos(api.getKpis());
                long ahora = System.currentTimeMillis();
                Rol rol = sesion.getRol();
                if (rol == Rol.SUPERVISOR) {
                    completarSupervisor(kpis, ahora);
                } else if (rol == Rol.ADMINISTRADOR) {
                    completarAdministrador(kpis);
                }
                cache.guardar(kpis, ahora);
                callback.onResult(Resource.success(new KpiCache.Copia(kpis, ahora)));
            } catch (FalloApi e) {
                callback.onResult(Resource.error(e.error));
            } catch (IOException e) {
                callback.onResult(Resource.error(ApiErrorMapper.desdeExcepcion(e)));
            }
        });
    }

    /** Avance de su obra: misma obra que filtra la API de KPIs (obras.id_supervisor = el usuario). */
    private void completarSupervisor(@NonNull KpisResponse kpis, long ahora) throws IOException, FalloApi {
        List<AsientoResponse> asientos = new ArrayList<>();
        int yo = sesion.getUserId();
        for (ObraResponse obra : datos(api.getObras(null, null))) {
            Integer idSupervisor = obra.getIdSupervisor();
            if (idSupervisor != null && idSupervisor == yo) {
                asientos.addAll(datos(api.getAsientosObra(obra.getId())));
            }
        }
        kpis.cerradosEsteMes = IndicadoresPanel.cerradosEnElMes(asientos, ahora, TimeZone.getDefault());
        kpis.nuevosUltimos7Dias = IndicadoresPanel.registradosUltimos7Dias(asientos, ahora);
    }

    /** Personal sin obra, por rol: a quién se puede asignar una obra nueva. */
    private void completarAdministrador(@NonNull KpisResponse kpis) throws IOException, FalloApi {
        kpis.residentesLibres = IndicadoresPanel.libres(datos(api.getResidentes()));
        kpis.supervisoresLibres = IndicadoresPanel.libres(datos(api.getSupervisores()));
    }

    /** Ejecuta la llamada y devuelve su {@code data}; cualquier fallo de la API se convierte en {@link AppError}. */
    @NonNull
    private static <T> T datos(@NonNull Call<ApiResponse<T>> llamada) throws IOException, FalloApi {
        Response<ApiResponse<T>> r = llamada.execute();
        if (!r.isSuccessful()) throw new FalloApi(ApiErrorMapper.desdeRespuesta(r));
        if (r.body() == null || r.body().getData() == null) {
            throw new FalloApi(ApiErrorMapper.desdeCuerpo(r.code(), r.body()));
        }
        return r.body().getData();
    }

    /** Error de la API ya normalizado, para cortar la cadena de llamadas en el primer fallo. */
    private static final class FalloApi extends Exception {
        @NonNull final AppError error;

        FalloApi(@NonNull AppError error) {
            super(null, null, false, false);
            this.error = error;
        }
    }
}
