package pe.edu.usat.sitelog.data.remote;

import android.content.Context;

import androidx.annotation.NonNull;

import java.util.concurrent.TimeUnit;

import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.logging.HttpLoggingInterceptor;
import pe.edu.usat.sitelog.BuildConfig;
import pe.edu.usat.sitelog.sharedpreferences.SessionManager;
import pe.edu.usat.sitelog.util.Constants;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import pe.edu.usat.sitelog.data.remote.api.ApiService;

/**
 * Cliente HTTP único de la app. El JWT se agrega en un interceptor centralizado
 * (sección 15), nunca manualmente en cada llamada.
 */
public final class RetrofitClient {

    private static final String HEADER_AUTH = "Authorization";

    private static volatile ApiService apiService;

    private RetrofitClient() {
    }

    public static ApiService getApiService(@NonNull Context context) {
        if (apiService == null) {
            synchronized (RetrofitClient.class) {
                if (apiService == null) {
                    apiService = crearRetrofit(SessionManager.getInstance(context))
                            .create(ApiService.class);
                }
            }
        }
        return apiService;
    }

    private static Retrofit crearRetrofit(SessionManager sessionManager) {
        HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
        logging.setLevel(BuildConfig.DEBUG
                ? HttpLoggingInterceptor.Level.BODY
                : HttpLoggingInterceptor.Level.NONE);
        logging.redactHeader(HEADER_AUTH);

        OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(new ConexionInterceptor())
                .addInterceptor(new AuthInterceptor(sessionManager))
                .addInterceptor(logging)
                .connectTimeout(Constants.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(Constants.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(Constants.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build();

        return new Retrofit.Builder()
                .baseUrl(BuildConfig.BASE_URL)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build();
    }

    /**
     * Inyecta {@code Authorization: Bearer <jwt>} y, si el servidor rechaza un token
     * enviado (401), cierra la sesión local para que la UI vuelva al Login.
     */
    /**
     * Informa a {@link ServidorMonitor} si cada petición llegó al servidor: así el aviso de «sin conexión
     * con el servidor» aparece en el mismo momento en que una pantalla falla, sin esperar al latido.
     */
    private static final class ConexionInterceptor implements Interceptor {
        @NonNull
        @Override
        public Response intercept(@NonNull Chain chain) throws java.io.IOException {
            ServidorMonitor monitor = ServidorMonitor.siExiste();
            try {
                Response response = chain.proceed(chain.request());
                if (monitor != null) monitor.reportarRespuesta();
                return response;
            } catch (java.io.IOException e) {
                if (monitor != null && !chain.call().isCanceled()) monitor.reportarFalla();
                throw e;
            }
        }
    }

    private static final class AuthInterceptor implements Interceptor {

        private final SessionManager sessionManager;

        AuthInterceptor(SessionManager sessionManager) {
            this.sessionManager = sessionManager;
        }

        @NonNull
        @Override
        public Response intercept(@NonNull Chain chain) throws java.io.IOException {
            Request original = chain.request();
            Request.Builder builder = original.newBuilder().header("Accept", "application/json");

            String token = sessionManager.getToken();
            boolean adjuntaToken = original.header(HEADER_AUTH) == null
                    && token != null && !token.trim().isEmpty();
            if (adjuntaToken) {
                builder.header(HEADER_AUTH, "Bearer " + token);
            }

            Response response = chain.proceed(builder.build());
            if (response.code() == 401 && adjuntaToken) {
                sessionManager.notificarSesionExpirada();
            }
            return response;
        }
    }
}
