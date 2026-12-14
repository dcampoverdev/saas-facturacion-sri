package ec.biu.cse6052.saas.exception;

import java.time.OffsetDateTime;
import java.util.List;

/** Formato estándar de error de la API (401, 403, 400, 422, 429, 502...). */
public record ApiError(OffsetDateTime timestamp, int status, String error, String codigo, String mensaje,
                       String path, List<String> detalles) {
    public static ApiError of(int status, String error, String codigo, String mensaje, String path, List<String> detalles) {
        return new ApiError(OffsetDateTime.now(), status, error, codigo, mensaje, path,
                detalles == null || detalles.isEmpty() ? null : detalles);
    }
}
