package ec.biu.cse6052.saas.sri;

import ec.biu.cse6052.saas.config.SriProperties;
import ec.biu.cse6052.saas.dto.MensajeSri;
import ec.biu.cse6052.saas.service.XmlFacturaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Cliente SOAP de los web services offline del SRI (ambiente de pruebas "celcer"):
 * RecepcionComprobantesOffline.validarComprobante y AutorizacionComprobantesOffline.autorizacionComprobante.
 */
@Component
public class SriClient {
    private static final Logger log = LoggerFactory.getLogger(SriClient.class);

    public record RespuestaRecepcion(String estado, List<MensajeSri> mensajes, String soapRespuesta) {}

    public record RespuestaAutorizacion(String estado, String numeroAutorizacion, String fechaAutorizacion,
                                        String ambiente, String comprobante, List<MensajeSri> mensajes, String soapRespuesta) {}

    private final SriProperties props;
    private final HttpClient http;

    public SriClient(SriProperties props) {
        this.props = props;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(props.timeoutSegundos())).build();
    }

    /** Envía el XML firmado (en Base64) al servicio de recepción. Estados: RECIBIDA / DEVUELTA. */
    public RespuestaRecepcion enviar(String xmlFirmado, String claveAcceso, EscenarioSri esc) throws Exception {
        if (esc != EscenarioSri.REAL) {
            if (esc == EscenarioSri.DEVUELTA) {
                return new RespuestaRecepcion("DEVUELTA", List.of(new MensajeSri("43", "CLAVE ACCESO REGISTRADA",
                        "La clave de acceso " + claveAcceso + " ya fue registrada (respuesta SIMULADA)", "ERROR")), "<simulado/>");
            }
            return new RespuestaRecepcion("RECIBIDA", List.of(), "<simulado/>");
        }
        String b64 = Base64.getEncoder().encodeToString(xmlFirmado.getBytes(StandardCharsets.UTF_8));
        String soap = """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:ec="http://ec.gob.sri.ws.recepcion">\
                <soapenv:Header/><soapenv:Body><ec:validarComprobante><xml>%s</xml></ec:validarComprobante>\
                </soapenv:Body></soapenv:Envelope>""".formatted(b64);
        String resp = post(props.recepcionUrl(), soap);
        Document d = XmlFacturaService.parse(resp);
        String estado = texto(d.getDocumentElement(), "estado");
        return new RespuestaRecepcion(estado, mensajes(d.getDocumentElement()), resp);
    }

    /** Consulta la autorización por clave de acceso. Estados: AUTORIZADO / NO AUTORIZADO / EN PROCESO. */
    public RespuestaAutorizacion autorizar(String claveAcceso, String xmlFirmado, EscenarioSri esc) throws Exception {
        if (esc != EscenarioSri.REAL) {
            String fecha = OffsetDateTime.now().toString();
            MensajeSri sim = new MensajeSri("SIM", "Respuesta SIMULADA (escenario " + esc + "): no se contactó al SRI", null, "ADVERTENCIA");
            return switch (esc) {
                case NO_AUTORIZADO -> new RespuestaAutorizacion("NO AUTORIZADO", null, fecha, "PRUEBAS", xmlFirmado,
                        List.of(new MensajeSri("39", "FIRMA INVALIDA", "La firma es invalida [Firma inválida (firma y/o certificados alterados)]", "ERROR"), sim),
                        "<simulado/>");
                case EN_PROCESO -> new RespuestaAutorizacion("EN PROCESO", null, null, null, null, List.of(sim), "<simulado/>");
                default -> new RespuestaAutorizacion("AUTORIZADO", claveAcceso, fecha, "PRUEBAS", xmlFirmado, List.of(sim), "<simulado/>");
            };
        }
        String soap = """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:ec="http://ec.gob.sri.ws.autorizacion">\
                <soapenv:Header/><soapenv:Body><ec:autorizacionComprobante><claveAccesoComprobante>%s</claveAccesoComprobante>\
                </ec:autorizacionComprobante></soapenv:Body></soapenv:Envelope>""".formatted(claveAcceso);
        String resp = post(props.autorizacionUrl(), soap);
        Document d = XmlFacturaService.parse(resp);
        NodeList auts = d.getElementsByTagNameNS("*", "autorizacion");
        if (auts.getLength() == 0) {
            return new RespuestaAutorizacion("EN PROCESO", null, null, null, null, List.of(), resp);
        }
        // Si hay varias, se prioriza la AUTORIZADO
        Element elegida = (Element) auts.item(0);
        for (int i = 0; i < auts.getLength(); i++) {
            Element a = (Element) auts.item(i);
            if ("AUTORIZADO".equals(texto(a, "estado"))) { elegida = a; break; }
        }
        return new RespuestaAutorizacion(texto(elegida, "estado"), texto(elegida, "numeroAutorizacion"),
                texto(elegida, "fechaAutorizacion"), texto(elegida, "ambiente"), texto(elegida, "comprobante"),
                mensajes(elegida), resp);
    }

    private String post(String url, String soap) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(props.timeoutSegundos()))
                .header("Content-Type", "text/xml; charset=utf-8")
                .header("SOAPAction", "")
                .POST(HttpRequest.BodyPublishers.ofString(soap, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        log.info("SRI {} -> HTTP {}", url, r.statusCode());
        if (r.statusCode() >= 400 && (r.body() == null || !r.body().contains("Envelope"))) {
            throw new IllegalStateException("El SRI respondió HTTP " + r.statusCode());
        }
        return r.body();
    }

    private static List<MensajeSri> mensajes(Element ctx) {
        List<MensajeSri> out = new ArrayList<>();
        NodeList ms = ctx.getElementsByTagNameNS("*", "mensaje");
        for (int i = 0; i < ms.getLength(); i++) {
            Element m = (Element) ms.item(i);
            if (m.getElementsByTagNameNS("*", "identificador").getLength() == 0) continue; // nodo <mensaje> de texto
            out.add(new MensajeSri(texto(m, "identificador"), texto(m, "mensaje"), texto(m, "informacionAdicional"), texto(m, "tipo")));
        }
        return out;
    }

    /** Texto del primer hijo directo (o descendiente) con ese nombre local. */
    private static String texto(Element ctx, String nombre) {
        for (Node n = ctx.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && nombre.equals(e.getLocalName())) return e.getTextContent().trim();
        }
        NodeList l = ctx.getElementsByTagNameNS("*", nombre);
        return l.getLength() > 0 ? l.item(0).getTextContent().trim() : null;
    }
}
