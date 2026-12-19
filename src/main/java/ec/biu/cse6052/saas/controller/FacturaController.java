package ec.biu.cse6052.saas.controller;

import ec.biu.cse6052.saas.dto.FacturaRequest;
import ec.biu.cse6052.saas.dto.FacturaResponse;
import ec.biu.cse6052.saas.dto.ValidacionResponse;
import ec.biu.cse6052.saas.exception.NegocioException;
import ec.biu.cse6052.saas.model.ClienteSaas;
import ec.biu.cse6052.saas.service.ClienteService;
import ec.biu.cse6052.saas.sri.EscenarioSri;
import ec.biu.cse6052.saas.service.FacturacionService;
import ec.biu.cse6052.saas.service.XmlFacturaService;
import ec.biu.cse6052.saas.service.XsdValidatorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "2. Facturación electrónica", description = "Flujo JSON -> XML -> XSD -> firma -> SRI -> PDF (requiere JWT)")
public class FacturaController {
    private static final MediaType XML = new MediaType("application", "xml", java.nio.charset.StandardCharsets.UTF_8);

    private final FacturacionService facturacion;
    private final ClienteService clientes;
    private final XsdValidatorService xsd;

    public FacturaController(FacturacionService facturacion, ClienteService clientes, XsdValidatorService xsd) {
        this.facturacion = facturacion;
        this.clientes = clientes;
        this.xsd = xsd;
    }

    @PostMapping("/facturas/validar")
    @Operation(summary = "Paso 1: valida la estructura y reglas de negocio del JSON y calcula los totales")
    public ValidacionResponse validar(@Valid @RequestBody FacturaRequest req, Authentication auth) {
        return facturacion.validarJson(req, cliente(auth));
    }

    @PostMapping(value = "/facturas/xml", produces = "application/xml")
    @Operation(summary = "Pasos 2-3: transforma el JSON a XML (factura v2.1.0) y lo valida contra el XSD del SRI")
    public ResponseEntity<String> xml(@Valid @RequestBody FacturaRequest req, Authentication auth) {
        var gen = facturacion.generarXml(req, cliente(auth));
        return ResponseEntity.ok().contentType(XML)
                .header("X-Clave-Acceso", gen.factura().claveAcceso())
                .header("X-Validacion-XSD", "OK")
                .body(gen.xml());
    }

    @PostMapping(value = "/xml/validar", consumes = {"application/xml", "text/xml", "text/plain"})
    @Operation(summary = "Valida cualquier XML de factura contra factura_V2.1.0.xsd")
    public ValidacionResponse validarXml(@RequestBody String xml) {
        try {
            List<String> errores = xsd.validar(XmlFacturaService.parse(xml));
            return new ValidacionResponse(errores.isEmpty(), "XSD", errores, null);
        } catch (IllegalArgumentException e) {
            return new ValidacionResponse(false, "XML_BIEN_FORMADO", List.of(e.getMessage()), null);
        }
    }

    @PostMapping(value = "/facturas/firmar", produces = "application/xml")
    @Operation(summary = "Pasos 2-4: genera el XML, lo valida y lo firma con XAdES-BES (no lo envía al SRI)")
    public ResponseEntity<String> firmar(@Valid @RequestBody FacturaRequest req, Authentication auth) {
        var gen = facturacion.generarXml(req, cliente(auth));
        String firmado = facturacion.firmar(gen.documento());
        return ResponseEntity.ok().contentType(XML)
                .header("X-Clave-Acceso", gen.factura().claveAcceso())
                .header("X-Firma", facturacion.firmaDePrueba() ? "XAdES-BES (certificado de prueba)" : "XAdES-BES")
                .body(firmado);
    }

    @PostMapping("/facturas")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Flujo completo: valida, genera XML, valida XSD, firma, envía al SRI de pruebas, consulta la autorización y devuelve JSON (+PDF opcional)")
    public FacturaResponse emitir(@Valid @RequestBody FacturaRequest req,
                                  @Parameter(description = "Incluir el RIDE en PDF (Base64) en la respuesta")
                                  @RequestParam(defaultValue = "false") boolean incluirPdf,
                                  @Parameter(description = "Solo con SRI_SIMULADO=true: AUTORIZADO, NO_AUTORIZADO, DEVUELTA o EN_PROCESO. REAL envía al SRI de pruebas.")
                                  @RequestParam(required = false) EscenarioSri escenarioSri,
                                  Authentication auth) {
        return facturacion.emitir(req, cliente(auth), incluirPdf, escenarioSri);
    }

    @GetMapping("/facturas")
    @Operation(summary = "Lista las facturas emitidas por el cliente autenticado")
    public List<FacturaResponse> listar(Authentication auth) {
        return facturacion.listar(cliente(auth));
    }

    @GetMapping("/facturas/{claveAcceso}")
    @Operation(summary = "Detalle de una factura con la traza de cada etapa")
    public FacturaResponse detalle(@PathVariable String claveAcceso, Authentication auth) {
        return facturacion.respuesta(facturacion.obtener(cliente(auth), claveAcceso), false);
    }

    @GetMapping("/facturas/{claveAcceso}/estado")
    @Operation(summary = "Paso 6: consulta nuevamente el estado de autorización en el SRI")
    public FacturaResponse estado(@PathVariable String claveAcceso, Authentication auth) {
        return facturacion.consultarEstado(cliente(auth), claveAcceso);
    }

    @GetMapping(value = "/facturas/{claveAcceso}/xml", produces = "application/xml")
    @Operation(summary = "Descarga el XML firmado")
    public ResponseEntity<String> descargarXml(@PathVariable String claveAcceso, Authentication auth) {
        var r = facturacion.obtener(cliente(auth), claveAcceso);
        if (r.xmlFirmado == null) throw new NegocioException(HttpStatus.CONFLICT, "SIN_FIRMA", "La factura no fue firmada");
        return ResponseEntity.ok().contentType(XML)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + claveAcceso + ".xml\"")
                .body(r.xmlFirmado);
    }

    @GetMapping(value = "/facturas/{claveAcceso}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(summary = "Paso 7: descarga el RIDE (PDF) generado con XSL-FO")
    public ResponseEntity<byte[]> pdf(@PathVariable String claveAcceso, Authentication auth) {
        byte[] pdf = facturacion.pdf(cliente(auth), claveAcceso);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"RIDE-" + claveAcceso + ".pdf\"")
                .body(pdf);
    }

    @GetMapping("/suscripcion")
    @Operation(summary = "Plan y cuota de facturas del cliente")
    public Map<String, Object> suscripcion(Authentication auth) {
        ClienteSaas c = cliente(auth);
        return Map.of("plan", c.config().plan(), "cuotaTotal", c.cuota(), "usadas", c.emitidas(), "disponibles", c.disponibles());
    }

    private ClienteSaas cliente(Authentication auth) {
        return clientes.obtener(auth.getName());
    }
}
