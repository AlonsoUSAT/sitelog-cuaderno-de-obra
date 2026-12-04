package pe.edu.usat.sitelog.data.remote.api;

import java.util.List;
import java.util.Map;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;

import pe.edu.usat.sitelog.data.remote.dto.request.AsientoRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.AsignacionRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.EstadoObraRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.EstadoUsuarioRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.UsuarioRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.FrenteRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.ObraRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.ComentarioRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.EstadoIncidenciaRequest;
import pe.edu.usat.sitelog.data.remote.dto.request.LoginRequest;
import pe.edu.usat.sitelog.data.remote.dto.response.ApiResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.AsientoResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.FrenteResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.HistorialResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.IncidenciaResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.KpisResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.LoginResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.ObraResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.UsuarioResponse;
import pe.edu.usat.sitelog.data.remote.dto.response.VerificacionResponse;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Part;
import retrofit2.http.Path;
import retrofit2.http.Query;

/**
 * Endpoints de la API REST de SiteLog (ver api/CONTRATO_API.md).
 * Todas las respuestas JSON usan el formato único {@link ApiResponse}: el contenido viaja en {@code data}.
 */
public interface ApiService {

    // --- Módulo 1: Autenticación y sesión ---

    @POST("auth/login")
    Call<ApiResponse<LoginResponse>> login(@Body LoginRequest request);

    @POST("auth/fcm-token")
    Call<ApiResponse<Void>> registrarFcmToken(@Body Map<String, String> body);

    /**
     * Se envía con el token explícito porque la sesión local se borra inmediatamente
     * después del cierre de sesión, antes de que la petición salga.
     */
    @DELETE("auth/fcm-token")
    Call<ApiResponse<Void>> desasociarFcmToken(@Header("Authorization") String bearerToken);

    // --- Módulo 2: Obras y frentes ---

    @GET("obras")
    Call<ApiResponse<List<ObraResponse>>> getObras(
            @Query("estado") String estado,
            @Query("residente") Integer idResidente
    );

    @GET("obras/{id}")
    Call<ApiResponse<ObraResponse>> getObraDetalle(@Path("id") int obraId);

    /** El Administrador registra una obra con su Residente y Supervisor. */
    @POST("obras")
    Call<ApiResponse<ObraResponse>> crearObra(@Body ObraRequest request);

    /** El Administrador agrega un frente con su geocerca circular. */
    @POST("obras/{id}/frentes")
    Call<ApiResponse<FrenteResponse>> crearFrente(@Path("id") int obraId, @Body FrenteRequest request);

    @GET("obras/{id}/frentes")
    Call<ApiResponse<List<FrenteResponse>>> getFrentesObra(@Path("id") int obraId);

    /** Lista completa de la obra; los filtros se aplican en Room para que funcionen offline. */
    @GET("obras/{id}/asientos")
    Call<ApiResponse<List<AsientoResponse>>> getAsientosObra(@Path("id") int obraId);

    /** Módulo 2: el Administrador asigna Residente y Supervisor a una obra. */
    @PUT("obras/{id}/estado")
    Call<ApiResponse<ObraResponse>> cambiarEstadoObra(@Path("id") int obraId, @Body EstadoObraRequest request);

    @PUT("obras/{id}/asignacion")
    Call<ApiResponse<ObraResponse>> asignarResponsables(@Path("id") int obraId, @Body AsignacionRequest request);

    /** Administración de cuentas (solo Administrador). */
    @GET("usuarios")
    Call<ApiResponse<List<UsuarioResponse>>> getUsuarios();

    @POST("usuarios")
    Call<ApiResponse<UsuarioResponse>> crearUsuario(@Body UsuarioRequest request);

    @PUT("usuarios/{id}/estado")
    Call<ApiResponse<UsuarioResponse>> cambiarEstadoUsuario(@Path("id") int idUsuario,
                                                            @Body EstadoUsuarioRequest request);

    @PUT("usuarios/{id}")
    Call<ApiResponse<UsuarioResponse>> actualizarUsuario(@Path("id") int idUsuario, @Body UsuarioRequest request);

    @DELETE("usuarios/{id}")
    Call<ApiResponse<Object>> eliminarUsuario(@Path("id") int idUsuario);

    @GET("usuarios/residentes")
    Call<ApiResponse<List<UsuarioResponse>>> getResidentes();

    @GET("usuarios/supervisores")
    Call<ApiResponse<List<UsuarioResponse>>> getSupervisores();

    // --- Módulo 3: Asientos ---

    /** BORRADOR → REGISTRADO. Idempotente por uuid_operacion (201 nuevo, 200 reintento). */
    @POST("asientos")
    Call<ApiResponse<AsientoResponse>> registrarAsiento(@Body AsientoRequest request);

    @GET("asientos/{id}")
    Call<ApiResponse<AsientoResponse>> getAsiento(@Path("id") int asientoId);

    @GET("asientos/{id}/historial")
    Call<ApiResponse<List<HistorialResponse>>> getHistorial(@Path("id") int asientoId);

    /** REGISTRADO → OBSERVADO (Supervisor, comentario obligatorio). */
    @POST("asientos/{id}/observar")
    Call<ApiResponse<AsientoResponse>> observar(@Path("id") int asientoId, @Body ComentarioRequest body);

    /** REGISTRADO u OBSERVADO → CERRADO con absolución (Supervisor). */
    @POST("asientos/{id}/absolver")
    Call<ApiResponse<AsientoResponse>> absolver(@Path("id") int asientoId, @Body ComentarioRequest body);

    /** REGISTRADO → CERRADO con conformidad (contraparte). */
    @POST("asientos/{id}/conformidad")
    Call<ApiResponse<AsientoResponse>> conformidad(@Path("id") int asientoId, @Body ComentarioRequest body);

    // --- Módulo 4: Incidencias y evidencias ---

    /**
     * Registra una incidencia (Residente) en multipart/form-data, con foto opcional en el campo
     * {@code fotos}. Idempotente por uuid_operacion (201 nueva / 200 reintento). 409 si el asiento
     * está CERRADO. El servidor calcula el SHA-256 de cada archivo.
     */
    @Multipart
    @POST("asientos/{id}/incidencias")
    Call<ApiResponse<IncidenciaResponse>> registrarIncidencia(
            @Path("id") int asientoId,
            @Part("uuid_operacion") RequestBody uuidOperacion,
            @Part("tipo_incidencia") RequestBody tipoIncidencia,
            @Part("descripcion") RequestBody descripcion,
            @Part("impacto_contractual") RequestBody impactoContractual,
            @Part MultipartBody.Part foto);

    /** ABIERTA → EN_ATENCION → RESUELTA (Supervisor). */
    @PUT("incidencias/{id}/estado")
    Call<ApiResponse<IncidenciaResponse>> cambiarEstadoIncidencia(@Path("id") int incidenciaId,
                                                             @Body EstadoIncidenciaRequest body);

    // --- Módulo 8: Supervisión ---

    /** KPIs contractuales: el Supervisor ve sus obras; el Administrador, todas. */
    @GET("supervision/kpis-contractuales")
    Call<ApiResponse<KpisResponse>> getKpis();

    // --- Verificación pública del sello (sección 9.3) ---

    /** Recalcula hash y sello HMAC: VÁLIDO, ALTERADO o NO_ENCONTRADO. Público y con límite de peticiones. */
    @GET("verificar/{token}")
    Call<ApiResponse<VerificacionResponse>> verificar(@Path("token") String token);
}
