package ec.biu.cse6052.saas.service;

import ec.biu.cse6052.saas.config.SriProperties;
import ec.biu.cse6052.saas.dto.FacturaRequest;
import ec.biu.cse6052.saas.dto.FacturaResponse;
import ec.biu.cse6052.saas.dto.ValidacionResponse;
import ec.biu.cse6052.saas.exception.NegocioException;
import ec.biu.cse6052.saas.model.ClienteSaas;
import ec.biu.cse6052.saas.model.FacturaCalculada;
import ec.biu.cse6052.saas.model.FacturaRegistro;
import ec.biu.cse6052.saas.signature.CertificadoService;
import ec.biu.cse6052.saas.signature.XadesBesSigner;
import ec.biu.cse6052.saas.sri.EscenarioSri;
import ec.biu.cse6052.saas.sri.SriClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Orquesta el flujo completo de facturación electrónica:
 * JSON -> validación -> XML -> XSD -> firma XAdES-BES -> recepción SRI -> autorización SRI -> RIDE PDF.
 */
@Service
public class FacturacionService {
    private static final Logger log = LoggerFactory.getLogger(FacturacionService.class);

    public record XmlGenerado(FacturaCalculada factura, Document documento, String xml) {}

    private final ValidadorFacturaService validador;
    private final XmlFacturaService xmlService;
    private final XsdValidatorService xsdValidator;
    private final XadesBesSigner signer;
    private final CertificadoService certificados;
    private final SriClient sri;
    private final RidePdfService ride;
    private final FacturaRepository repo;
    private final SriProperties sriProps;

    public FacturacionService(ValidadorFacturaService validador, XmlFacturaService xmlService, XsdValidatorService xsdValidator,
                              XadesBesSigner signer, CertificadoService certificados, SriClient sri, RidePdfService ride,
                              FacturaRepository repo, SriProperties sriProps) {
        this.validador = validador;
        this.xmlService = xmlService;
        this.xsdValidator = xsdValidator;
        this.signer = signer;
        this.certificados = certificados;
        this.sri = sri;
        this.ride = ride;
        this.repo = repo;
        this.sriProps = sriProps;
    }

    // ---------- Paso 1: validación del JSON ----------
    public ValidacionResponse validarJson(FacturaRequest req, ClienteSaas cliente) {
        List<String> errores = validador.reglasNegocio(req);
        if (!errores.isEmpty()) return new ValidacionResponse(false, "REGLAS_NEGOCIO", errores, null);
        try {
            FacturaCalculada fc = validador.calcular(req, cliente, secuencialDe(req, null));
            return new ValidacionResponse(true, "JSON", List.of(), validador.totales(fc));
        } catch (NegocioException e) {
            if (e.getStatus() == HttpStatus.FORBIDDEN) throw e;
            return new ValidacionResponse(false, "REGLAS_NEGOCIO", e.getDetalles(), null);
        }
    }

    // ---------- Pasos 2 y 3: JSON -> XML y validación XSD ----------
    public XmlGenerado generarXml(FacturaRequest req, ClienteSaas cliente, String secuencial) {
        FacturaCalculada fc = validador.calcular(req, cliente, secuencial);
        Document doc = xmlService.construir(fc);
        List<String> erroresXsd = xsdValidator.validar(doc);
        if (!erroresXsd.isEmpty()) {
            throw new NegocioException(HttpStatus.UNPROCESSABLE_ENTITY, "XSD_INVALIDO",
                    "El XML generado no cumple el esquema factura_V2.1.0.xsd", erroresXsd);
        }
        return new XmlGenerado(fc, doc, XmlFacturaService.aTexto(doc, true));
    }

    public XmlGenerado generarXml(FacturaRequest req, ClienteSaas cliente) {
        return generarXml(req, cliente, secuencialDe(req, null));
    }

    // ---------- Paso 4: firma electrónica XAdES-BES ----------
    public String firmar(Document doc) {
        try {
            signer.firmar(doc, certificados.credencial());
            List<String> erroresXsd = xsdValidator.validar(doc);
            if (!erroresXsd.isEmpty()) {
                throw new NegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "FIRMA_XSD_INVALIDO", "El XML firmado no cumple el XSD", erroresXsd);
            }
            if (!signer.verificar(XmlFacturaService.parse(XmlFacturaService.aTexto(doc, false)))) {
                throw new NegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "FIRMA_INVALIDA", "La verificación de la firma falló");
            }
            return XmlFacturaService.aTexto(doc, false);
        } catch (NegocioException e) {
            throw e;
        } catch (Exception e) {
            throw new NegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_FIRMA", "No se pudo firmar el comprobante: " + e.getMessage());
        }
    }

    public boolean firmaDePrueba() { return certificados.credencial().deprueba(); }

    // ---------- Flujo completo: pasos 1 a 7 ----------
    /** Escenario efectivo: REAL salvo que el servicio esté en modo simulado. */
    public EscenarioSri resolverEscenario(EscenarioSri pedido) {
        if (pedido == null) return sriProps.simulado() ? EscenarioSri.AUTORIZADO : EscenarioSri.REAL;
        if (pedido != EscenarioSri.REAL && !sriProps.simulado()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "ESCENARIO_NO_PERMITIDO",
                    "Los escenarios simulados solo están disponibles cuando el servicio corre con SRI_SIMULADO=true");
        }
        return pedido;
    }

    public FacturaResponse emitir(FacturaRequest req, ClienteSaas cliente, boolean incluirPdf) {
        return emitir(req, cliente, incluirPdf, null);
    }

    public FacturaResponse emitir(FacturaRequest req, ClienteSaas cliente, boolean incluirPdf, EscenarioSri pedido) {
        EscenarioSri escenario = resolverEscenario(pedido);
        if (cliente.disponibles() <= 0) {
            throw new NegocioException(HttpStatus.TOO_MANY_REQUESTS, "CUOTA_AGOTADA",
                    "El plan " + cliente.config().plan() + " permite " + cliente.cuota() + " facturas y ya fueron utilizadas");
        }
        // 1. Validación del JSON (Bean Validation ya se aplicó en el controlador) + reglas de negocio
        List<String> errores = validador.reglasNegocio(req);
        if (!errores.isEmpty()) throw new NegocioException(HttpStatus.UNPROCESSABLE_ENTITY, "REGLAS_NEGOCIO", "La factura no cumple las reglas del SRI", errores);

        // 2-3. JSON -> XML + XSD
        XmlGenerado gen = generarXml(req, cliente, secuencialDe(req, cliente));
        FacturaCalculada fc = gen.factura();
        if (!cliente.consumirCuota()) {
            throw new NegocioException(HttpStatus.TOO_MANY_REQUESTS, "CUOTA_AGOTADA", "Cuota de facturas agotada");
        }
        FacturaRegistro reg = new FacturaRegistro(cliente.username(), fc.claveAcceso(), fc.numero(), fc.importeTotal(),
                fc.comprador().razonSocial());
        reg.escenario = escenario;
        repo.guardar(reg);
        reg.etapa("VALIDACION_JSON", "OK", fc.lineas().size() + " ítems; total USD " + fc.importeTotal());
        reg.etapa("TRANSFORMACION_XML", "OK", "factura v2.1.0, clave de acceso " + fc.claveAcceso());
        reg.etapa("VALIDACION_XSD", "OK", "factura_V2.1.0.xsd");

        // 4. Firma
        reg.xmlFirmado = firmar(gen.documento());
        reg.etapa("FIRMA_XADES_BES", "OK", firmaDePrueba()
                ? "RSA-SHA1 con certificado AUTOFIRMADO de prueba (no reconocido por el SRI)"
                : "RSA-SHA1 con certificado .p12 del emisor");

        // 5. Envío al SRI (recepción)
        try {
            var rec = sri.enviar(reg.xmlFirmado, reg.claveAcceso, escenario);
            reg.estadoRecepcion = rec.estado();
            reg.mensajesSri = rec.mensajes();
            reg.etapa("RECEPCION_SRI", rec.estado(), escenario == EscenarioSri.REAL ? sriProps.recepcionUrl() : "SIMULADO (" + escenario + ")");
            if (!"RECIBIDA".equals(rec.estado())) {
                reg.estado = "DEVUELTA";
                return respuesta(reg, incluirPdf);
            }
            // 6. Consulta de autorización (con reintentos mientras está EN PROCESO)
            consultarAutorizacion(reg);
        } catch (Exception e) {
            log.warn("Error de comunicación con el SRI para {}", reg.claveAcceso, e);
            reg.estado = "ERROR_COMUNICACION_SRI";
            reg.etapa(reg.estadoRecepcion == null ? "RECEPCION_SRI" : "AUTORIZACION_SRI", "ERROR", e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        // 7. Respuesta JSON + PDF
        return respuesta(reg, incluirPdf);
    }

    /** Re-consulta el estado de una factura en el SRI. */
    public FacturaResponse consultarEstado(ClienteSaas cliente, String clave) {
        FacturaRegistro reg = obtener(cliente, clave);
        if (reg.xmlFirmado == null) throw new NegocioException(HttpStatus.CONFLICT, "SIN_FIRMA", "La factura no fue firmada");
        try {
            if (reg.estadoRecepcion == null) {   // nunca llegó al SRI: se reenvía
                var rec = sri.enviar(reg.xmlFirmado, reg.claveAcceso, reg.escenario);
                reg.estadoRecepcion = rec.estado();
                reg.mensajesSri = rec.mensajes();
                reg.etapa("RECEPCION_SRI", rec.estado(), "reenvío");
                if (!"RECIBIDA".equals(rec.estado())) { reg.estado = "DEVUELTA"; return respuesta(reg, false); }
            }
            // En la simulación EN_PROCESO, la siguiente consulta ya obtiene la autorización
            if (reg.escenario == EscenarioSri.EN_PROCESO) reg.escenario = EscenarioSri.AUTORIZADO;
            consultarAutorizacion(reg);
        } catch (Exception e) {
            reg.etapa("AUTORIZACION_SRI", "ERROR", e.getClass().getSimpleName() + ": " + e.getMessage());
            throw new NegocioException(HttpStatus.BAD_GATEWAY, "SRI_NO_DISPONIBLE", "No se pudo consultar el SRI: " + e.getMessage());
        }
        return respuesta(reg, false);
    }

    private void consultarAutorizacion(FacturaRegistro reg) throws Exception {
        SriClient.RespuestaAutorizacion aut = null;
        for (int i = 1; i <= Math.max(1, sriProps.intentosAutorizacion()); i++) {
            boolean real = reg.escenario == EscenarioSri.REAL;
            if (real) Thread.sleep(sriProps.esperaEntreIntentosMs());
            aut = sri.autorizar(reg.claveAcceso, reg.xmlFirmado, reg.escenario);
            if (!real && "EN PROCESO".equals(aut.estado())) break;
            if (!"EN PROCESO".equals(aut.estado()) && !"PPR".equals(aut.estado())) break;
        }
        reg.estadoAutorizacion = aut.estado();
        reg.numeroAutorizacion = aut.numeroAutorizacion();
        reg.fechaAutorizacion = aut.fechaAutorizacion();
        reg.ambienteAutorizacion = aut.ambiente();
        if (!aut.mensajes().isEmpty()) reg.mensajesSri = aut.mensajes();
        // Estado final: AUTORIZADO / NO AUTORIZADO, o RECIBIDA si la autorización sigue en proceso
        boolean pendiente = "EN PROCESO".equals(aut.estado()) || "PPR".equals(aut.estado());
        reg.estado = !pendiente ? aut.estado() : "DEVUELTA".equals(reg.estadoRecepcion) ? "DEVUELTA" : "RECIBIDA";
        reg.etapa("AUTORIZACION_SRI", aut.estado(), aut.numeroAutorizacion() == null ? "" : "No. " + aut.numeroAutorizacion());
    }

    public byte[] pdf(ClienteSaas cliente, String clave) {
        return pdf(obtener(cliente, clave));
    }

    private byte[] pdf(FacturaRegistro reg) {
        try {
            String leyenda;
            if ("AUTORIZADO".equals(reg.estado)) {
                leyenda = "1".equals(sriProps.ambiente()) ? "AMBIENTE DE PRUEBAS SRI - SIN VALIDEZ TRIBUTARIA" : "";
            } else {
                leyenda = "DOCUMENTO NO AUTORIZADO POR EL SRI (estado: " + reg.estado + ") - SIN VALIDEZ TRIBUTARIA";
            }
            if (firmaDePrueba()) leyenda += " · Firmado con certificado de prueba autofirmado";
            return ride.generar(reg.xmlFirmado, reg.estado, reg.numeroAutorizacion, reg.fechaAutorizacion, leyenda, reg.claveAcceso);
        } catch (Exception e) {
            throw new NegocioException(HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_PDF", "No se pudo generar el RIDE: " + e.getMessage());
        }
    }

    public FacturaRegistro obtener(ClienteSaas cliente, String clave) {
        if (!ClaveAccesoService.esValida(clave)) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "CLAVE_INVALIDA", "La clave de acceso debe tener 49 dígitos y dígito verificador válido");
        }
        return repo.buscar(cliente.username(), clave).orElseThrow(() ->
                new NegocioException(HttpStatus.NOT_FOUND, "FACTURA_NO_ENCONTRADA", "No existe una factura del cliente con esa clave de acceso"));
    }

    public List<FacturaResponse> listar(ClienteSaas cliente) {
        return repo.listar(cliente.username()).stream().map(this::respuestaResumen).toList();
    }

    public FacturaResponse respuesta(FacturaRegistro r, boolean incluirPdf) {
        Map<String, String> enlaces = new LinkedHashMap<>();
        String base = "/api/v1/facturas/" + r.claveAcceso;
        enlaces.put("detalle", base);
        enlaces.put("estado", base + "/estado");
        enlaces.put("xml", base + "/xml");
        enlaces.put("pdf", base + "/pdf");
        String pdf = null;
        if (incluirPdf && r.xmlFirmado != null) {
            pdf = Base64.getEncoder().encodeToString(pdf(r));
        }
        return new FacturaResponse(r.claveAcceso, r.numero, r.estado, descripcion(r.estado), r.estadoRecepcion, r.estadoAutorizacion,
                r.numeroAutorizacion, r.fechaAutorizacion, r.ambienteAutorizacion, r.importeTotal, r.comprador, r.creadaEn,
                List.copyOf(r.etapas), r.mensajesSri, enlaces, pdf);
    }

    private FacturaResponse respuestaResumen(FacturaRegistro r) {
        return new FacturaResponse(r.claveAcceso, r.numero, r.estado, descripcion(r.estado), r.estadoRecepcion, r.estadoAutorizacion,
                r.numeroAutorizacion, r.fechaAutorizacion, null, r.importeTotal, r.comprador, r.creadaEn, null, null,
                Map.of("detalle", "/api/v1/facturas/" + r.claveAcceso), null);
    }

    static String descripcion(String estado) {
        if (estado == null) return null;
        return switch (estado) {
            case "AUTORIZADO" -> "El SRI autorizó el comprobante";
            case "NO AUTORIZADO" -> "El SRI recibió el comprobante pero no lo autorizó; revise mensajesSri";
            case "DEVUELTA" -> "El SRI devolvió el comprobante en la recepción; revise mensajesSri, corrija y reenvíe";
            case "RECIBIDA" -> "El SRI recibió el comprobante y su autorización está en proceso; consulte /estado";
            case "ERROR_COMUNICACION_SRI" -> "No se pudo comunicar con el SRI; reintente con /estado";
            default -> estado;
        };
    }

    private String secuencialDe(FacturaRequest req, ClienteSaas cliente) {
        if (req.infoTributaria() != null && req.infoTributaria().secuencial() != null) return req.infoTributaria().secuencial();
        if (req.secuencial() != null && !req.secuencial().isBlank()) return req.secuencial();
        return cliente == null ? "1" : String.valueOf(cliente.siguienteSecuencial());
    }
}
