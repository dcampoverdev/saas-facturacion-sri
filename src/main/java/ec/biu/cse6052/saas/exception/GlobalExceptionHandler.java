package ec.biu.cse6052.saas.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validacion(MethodArgumentNotValidException ex, HttpServletRequest req) {
        List<String> detalles = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage()).sorted().toList();
        return build(HttpStatus.BAD_REQUEST, "JSON_INVALIDO", "La estructura del JSON de la factura no es válida", req, detalles);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> ilegible(HttpMessageNotReadableException ex, HttpServletRequest req) {
        String causa = ex.getMostSpecificCause() != null ? ex.getMostSpecificCause().getMessage() : ex.getMessage();
        return build(HttpStatus.BAD_REQUEST, "JSON_MAL_FORMADO", "El cuerpo de la petición no es un JSON bien formado", req,
                List.of(causa == null ? "" : causa.split("\n")[0]));
    }

    @ExceptionHandler(NegocioException.class)
    ResponseEntity<ApiError> negocio(NegocioException ex, HttpServletRequest req) {
        return build(ex.getStatus(), ex.getCodigo(), ex.getMessage(), req, ex.getDetalles());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> general(Exception ex, HttpServletRequest req) {
        log.error("Error no controlado en {}", req.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO", "Error interno del servidor", req,
                List.of(ex.getClass().getSimpleName() + ": " + ex.getMessage()));
    }

    private ResponseEntity<ApiError> build(HttpStatus s, String codigo, String msg, HttpServletRequest req, List<String> det) {
        return ResponseEntity.status(s).contentType(MediaType.APPLICATION_JSON)
                .body(ApiError.of(s.value(), s.getReasonPhrase(), codigo, msg, req.getRequestURI(), det));
    }
}
