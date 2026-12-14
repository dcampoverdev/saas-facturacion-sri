package ec.biu.cse6052.saas.exception;

import org.springframework.http.HttpStatus;

import java.util.List;

/** Error de negocio con estado HTTP y código propios. */
public class NegocioException extends RuntimeException {
    private final HttpStatus status;
    private final String codigo;
    private final List<String> detalles;

    public NegocioException(HttpStatus status, String codigo, String mensaje, List<String> detalles) {
        super(mensaje);
        this.status = status;
        this.codigo = codigo;
        this.detalles = detalles;
    }

    public NegocioException(HttpStatus status, String codigo, String mensaje) {
        this(status, codigo, mensaje, List.of());
    }

    public HttpStatus getStatus() { return status; }
    public String getCodigo() { return codigo; }
    public List<String> getDetalles() { return detalles; }
}
