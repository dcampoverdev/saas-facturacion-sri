package ec.biu.cse6052.saas.model;

import ec.biu.cse6052.saas.config.SaasProperties;
import ec.biu.cse6052.saas.dto.FacturaRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Factura lista para transformarse a XML: datos del emisor + JSON del ERP + importes calculados. */
public record FacturaCalculada(
        SaasProperties.Emisor emisor,
        String ambiente,
        String secuencial,
        LocalDate fechaEmision,
        String claveAcceso,
        FacturaRequest.Comprador comprador,
        List<Linea> lineas,
        List<TotalImpuesto> totalesImpuesto,
        BigDecimal totalSinImpuestos,
        BigDecimal totalDescuento,
        BigDecimal importeTotal,
        List<FacturaRequest.Pago> pagos,
        Map<String, String> infoAdicional) {

    public record Linea(FacturaRequest.Item item, BigDecimal descuento, BigDecimal precioTotalSinImpuesto,
                        String codigoPorcentaje, BigDecimal tarifa, BigDecimal valorIva) {}

    public record TotalImpuesto(String codigoPorcentaje, BigDecimal tarifa, BigDecimal baseImponible, BigDecimal valor) {}

    public String numero() {
        return emisor.estab() + "-" + emisor.ptoEmi() + "-" + secuencial;
    }

    public BigDecimal totalIva() {
        return totalesImpuesto.stream().map(TotalImpuesto::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
