package ec.biu.cse6052.saas.dto;

import java.math.BigDecimal;
import java.util.List;

public record ValidacionResponse(boolean valido, String etapa, List<String> errores, Totales totales) {
    public record Totales(BigDecimal totalSinImpuestos, BigDecimal totalDescuento, BigDecimal totalIva,
                          BigDecimal importeTotal, int items) {}
}
