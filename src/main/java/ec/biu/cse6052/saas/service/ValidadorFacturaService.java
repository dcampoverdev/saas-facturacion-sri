package ec.biu.cse6052.saas.service;

import ec.biu.cse6052.saas.config.SaasProperties;
import ec.biu.cse6052.saas.dto.FacturaRequest;
import ec.biu.cse6052.saas.dto.ValidacionResponse;
import ec.biu.cse6052.saas.exception.NegocioException;
import ec.biu.cse6052.saas.model.ClienteSaas;
import ec.biu.cse6052.saas.model.FacturaCalculada;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * Validación de negocio del JSON (más allá de Bean Validation) y cálculo de subtotales, IVA y total.
 */
@Service
public class ValidadorFacturaService {
    public static final ZoneId ECUADOR = ZoneId.of("America/Guayaquil");
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final BigDecimal LIMITE_CONSUMIDOR_FINAL = BigDecimal.valueOf(50);
    private static final Map<String, BigDecimal> TARIFAS_IVA = Map.of(
            "0", BigDecimal.ZERO, "2", BigDecimal.valueOf(12), "3", BigDecimal.valueOf(14), "4", BigDecimal.valueOf(15),
            "5", BigDecimal.valueOf(5), "6", BigDecimal.ZERO, "7", BigDecimal.ZERO, "8", BigDecimal.valueOf(8),
            "10", BigDecimal.valueOf(13));

    private final ClaveAccesoService claveAccesoService;
    private final String ambiente;

    public ValidadorFacturaService(ClaveAccesoService claveAccesoService,
                                   ec.biu.cse6052.saas.config.SriProperties sri) {
        this.claveAccesoService = claveAccesoService;
        this.ambiente = sri.ambiente();
    }

    /** Reglas de negocio del SRI sobre el JSON. Devuelve la lista de errores (vacía si es válido). */
    public List<String> reglasNegocio(FacturaRequest f) {
        List<String> errores = new ArrayList<>();
        var c = f.comprador();
        switch (c.tipoIdentificacion()) {
            case "05" -> { if (!cedulaValida(c.identificacion())) errores.add("comprador.identificacion: cédula ecuatoriana no válida (10 dígitos, módulo 10)"); }
            case "04" -> { if (!c.identificacion().matches("\\d{10}001")) errores.add("comprador.identificacion: el RUC debe tener 13 dígitos y terminar en 001"); }
            case "07" -> { if (!"9999999999999".equals(c.identificacion())) errores.add("comprador.identificacion: para consumidor final debe ser 9999999999999"); }
            default -> { }
        }
        LocalDate hoy = LocalDate.now(ECUADOR);
        if (f.fechaEmision() != null && f.fechaEmision().isAfter(hoy)) {
            errores.add("fechaEmision: no puede ser posterior a la fecha actual (" + hoy + ")");
        }
        var trib = f.infoTributaria();
        if (trib != null && trib.ambiente() != null && !trib.ambiente().equals(ambiente)) {
            errores.add("infoTributaria.ambiente: el servicio está configurado para el ambiente " + ambiente + ("1".equals(ambiente) ? " (pruebas)" : " (producción)"));
        }
        if (f.items() != null) {
            for (int i = 0; i < f.items().size(); i++) {
                var it = f.items().get(i);
                if (it.impuestos() != null && !it.impuestos().isEmpty()) {
                    var imp = it.impuestos().get(0);
                    if (it.codigoPorcentajeIva() != null && imp.codigoPorcentaje() != null && !it.codigoPorcentajeIva().equals(imp.codigoPorcentaje()))
                        errores.add("items[" + i + "]: codigoPorcentajeIva y impuestos[0].codigoPorcentaje no coinciden");
                    BigDecimal t = imp.codigoPorcentaje() == null ? null : TARIFAS_IVA.get(imp.codigoPorcentaje());
                    if (t != null && imp.tarifa() != null && imp.tarifa().compareTo(t) != 0)
                        errores.add("items[" + i + "].impuestos[0].tarifa: para el código " + imp.codigoPorcentaje() + " la tarifa es " + t.stripTrailingZeros().toPlainString());
                }
                if (it.cantidad() == null || it.precioUnitario() == null) continue;
                BigDecimal bruto = it.cantidad().multiply(it.precioUnitario()).setScale(2, RoundingMode.HALF_UP);
                BigDecimal desc = it.descuento() == null ? BigDecimal.ZERO : it.descuento();
                if (desc.compareTo(bruto) > 0) errores.add("items[" + i + "].descuento: no puede superar cantidad x precioUnitario (" + bruto + ")");
            }
        }
        return errores;
    }

    /** Valida y calcula; lanza 422 si hay errores de negocio. */
    public FacturaCalculada calcular(FacturaRequest f, ClienteSaas cliente, String secuencialAsignado) {
        List<String> errores = reglasNegocio(f);
        if (!errores.isEmpty()) {
            throw new NegocioException(HttpStatus.UNPROCESSABLE_ENTITY, "REGLAS_NEGOCIO", "La factura no cumple las reglas del SRI", errores);
        }
        List<FacturaCalculada.Linea> lineas = new ArrayList<>();
        Map<String, BigDecimal> basePorCodigo = new TreeMap<>();
        BigDecimal totalSinImp = BigDecimal.ZERO, totalDesc = BigDecimal.ZERO;
        for (var it : f.items()) {
            String cod = codigoIva(it);
            BigDecimal tarifa = TARIFAS_IVA.get(cod);
            BigDecimal desc = (it.descuento() == null ? BigDecimal.ZERO : it.descuento()).setScale(2, RoundingMode.HALF_UP);
            BigDecimal subtotal = it.cantidad().multiply(it.precioUnitario()).setScale(2, RoundingMode.HALF_UP).subtract(desc);
            BigDecimal iva = subtotal.multiply(tarifa).divide(CIEN, 2, RoundingMode.HALF_UP);
            lineas.add(new FacturaCalculada.Linea(it, desc, subtotal, cod, tarifa, iva));
            basePorCodigo.merge(cod, subtotal, BigDecimal::add);
            totalSinImp = totalSinImp.add(subtotal);
            totalDesc = totalDesc.add(desc);
        }
        List<FacturaCalculada.TotalImpuesto> totales = new ArrayList<>();
        BigDecimal totalIva = BigDecimal.ZERO;
        for (var e : basePorCodigo.entrySet()) {
            BigDecimal tarifa = TARIFAS_IVA.get(e.getKey());
            BigDecimal valor = e.getValue().multiply(tarifa).divide(CIEN, 2, RoundingMode.HALF_UP);
            totales.add(new FacturaCalculada.TotalImpuesto(e.getKey(), tarifa, e.getValue(), valor));
            totalIva = totalIva.add(valor);
        }
        BigDecimal importeTotal = totalSinImp.add(totalIva);

        List<String> erroresTotales = new ArrayList<>();
        if ("07".equals(f.comprador().tipoIdentificacion()) && importeTotal.compareTo(LIMITE_CONSUMIDOR_FINAL) > 0) {
            erroresTotales.add("comprador: una factura a CONSUMIDOR FINAL no puede superar USD 50.00 (total " + importeTotal + ")");
        }
        List<FacturaRequest.Pago> pagos = f.pagos();
        if (pagos == null || pagos.isEmpty()) {
            pagos = List.of(new FacturaRequest.Pago("01", importeTotal, null, null));
        } else {
            BigDecimal sumaPagos = pagos.stream().map(FacturaRequest.Pago::total).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (sumaPagos.subtract(importeTotal).abs().compareTo(new BigDecimal("0.01")) > 0) {
                erroresTotales.add("pagos: la suma de pagos (" + sumaPagos + ") no coincide con el importe total calculado (" + importeTotal + ")");
            }
        }
        if (!erroresTotales.isEmpty()) {
            throw new NegocioException(HttpStatus.UNPROCESSABLE_ENTITY, "REGLAS_NEGOCIO", "La factura no cumple las reglas del SRI", erroresTotales);
        }

        var emisor = emisorDe(f, cliente);
        LocalDate fecha = f.fechaEmision() != null ? f.fechaEmision() : LocalDate.now(ECUADOR);
        String secuencial = String.format("%09d", Long.parseLong(secuencialAsignado));
        String clave = claveAccesoService.generar(fecha, "01", emisor.ruc(), ambiente, emisor.estab(), emisor.ptoEmi(), secuencial, "1");
        return new FacturaCalculada(emisor, ambiente, secuencial, fecha, clave, f.comprador(), lineas, totales,
                totalSinImp, totalDesc, importeTotal, pagos, f.infoAdicional());
    }

    /** Código de porcentaje de IVA del ítem: bloque impuestos, forma abreviada o 15 % por defecto. */
    static String codigoIva(FacturaRequest.Item it) {
        if (it.impuestos() != null && !it.impuestos().isEmpty()) return it.impuestos().get(0).codigoPorcentaje();
        return it.codigoPorcentajeIva() == null ? "4" : it.codigoPorcentajeIva();
    }

    /**
     * Emisor del comprobante: el de la suscripción, con los datos del JSON si se envían. El RUC del
     * JSON debe ser el de la suscripción (un cliente no puede facturar a nombre de otro contribuyente).
     */
    public SaasProperties.Emisor emisorDe(FacturaRequest f, ClienteSaas cliente) {
        var base = cliente.emisor();
        var e = f.emisor();
        var t = f.infoTributaria();
        if (e != null && !base.ruc().equals(e.ruc())) {
            throw new NegocioException(HttpStatus.FORBIDDEN, "EMISOR_NO_AUTORIZADO",
                    "El RUC del emisor (" + e.ruc() + ") no corresponde a la suscripción del cliente autenticado");
        }
        return new SaasProperties.Emisor(base.ruc(),
                e != null && e.razonSocial() != null ? e.razonSocial() : base.razonSocial(),
                e != null && e.nombreComercial() != null ? e.nombreComercial() : base.nombreComercial(),
                e != null && e.dirMatriz() != null ? e.dirMatriz() : base.dirMatriz(),
                e != null && e.dirEstablecimiento() != null ? e.dirEstablecimiento() : base.dirEstablecimiento(),
                t != null && t.estab() != null ? t.estab() : base.estab(),
                t != null && t.ptoEmi() != null ? t.ptoEmi() : base.ptoEmi(),
                e != null && e.obligadoContabilidad() != null ? e.obligadoContabilidad() : base.obligadoContabilidad());
    }

    public ValidacionResponse.Totales totales(FacturaCalculada fc) {
        return new ValidacionResponse.Totales(fc.totalSinImpuestos(), fc.totalDescuento(), fc.totalIva(), fc.importeTotal(), fc.lineas().size());
    }

    /** Cédula ecuatoriana: 10 dígitos, provincia 01-24 (o 30), tercer dígito < 6, verificador módulo 10. */
    public static boolean cedulaValida(String ced) {
        if (ced == null || !ced.matches("\\d{10}")) return false;
        int prov = Integer.parseInt(ced.substring(0, 2));
        if ((prov < 1 || prov > 24) && prov != 30) return false;
        if (ced.charAt(2) - '0' >= 6) return false;
        int suma = 0;
        for (int i = 0; i < 9; i++) {
            int d = (ced.charAt(i) - '0') * (i % 2 == 0 ? 2 : 1);
            suma += d > 9 ? d - 9 : d;
        }
        int dv = (10 - suma % 10) % 10;
        return dv == ced.charAt(9) - '0';
    }
}
