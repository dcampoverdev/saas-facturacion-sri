package ec.biu.cse6052.saas.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** Resultado del procesamiento de una factura, con la traza de cada etapa del flujo. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FacturaResponse(
        String claveAcceso,
        String numeroFactura,
        String estado,
        String descripcionEstado,
        String estadoRecepcion,
        String estadoAutorizacion,
        String numeroAutorizacion,
        String fechaAutorizacion,
        String ambiente,
        BigDecimal importeTotal,
        String comprador,
        OffsetDateTime creadaEn,
        List<Etapa> etapas,
        List<MensajeSri> mensajesSri,
        Map<String, String> enlaces,
        String pdfBase64) {

    public record Etapa(int orden, String nombre, String resultado, String detalle) {}
}
