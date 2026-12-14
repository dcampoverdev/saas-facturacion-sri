package ec.biu.cse6052.saas.service;

import ec.biu.cse6052.saas.model.FacturaCalculada;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;

/** Transformación JSON (ya calculado) -> XML de la factura electrónica SRI versión 2.1.0. */
@Service
public class XmlFacturaService {
    private static final DateTimeFormatter DD_MM_YYYY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public Document construir(FacturaCalculada f) {
        Document doc = nuevoDocumentBuilder().newDocument();
        doc.setXmlStandalone(true);
        Element factura = doc.createElement("factura");
        factura.setAttribute("id", "comprobante");
        factura.setAttribute("version", "2.1.0");
        doc.appendChild(factura);

        var e = f.emisor();
        Element it = hijo(factura, "infoTributaria");
        txt(it, "ambiente", f.ambiente());
        txt(it, "tipoEmision", "1");
        txt(it, "razonSocial", e.razonSocial());
        if (e.nombreComercial() != null && !e.nombreComercial().isBlank()) txt(it, "nombreComercial", e.nombreComercial());
        txt(it, "ruc", e.ruc());
        txt(it, "claveAcceso", f.claveAcceso());
        txt(it, "codDoc", "01");
        txt(it, "estab", e.estab());
        txt(it, "ptoEmi", e.ptoEmi());
        txt(it, "secuencial", f.secuencial());
        txt(it, "dirMatriz", e.dirMatriz());

        Element inf = hijo(factura, "infoFactura");
        txt(inf, "fechaEmision", f.fechaEmision().format(DD_MM_YYYY));
        txt(inf, "dirEstablecimiento", e.dirEstablecimiento());
        txt(inf, "obligadoContabilidad", e.obligadoContabilidad());
        var c = f.comprador();
        txt(inf, "tipoIdentificacionComprador", c.tipoIdentificacion());
        txt(inf, "razonSocialComprador", c.razonSocial());
        txt(inf, "identificacionComprador", c.identificacion());
        if (c.direccion() != null && !c.direccion().isBlank()) txt(inf, "direccionComprador", c.direccion());
        txt(inf, "totalSinImpuestos", d2(f.totalSinImpuestos()));
        txt(inf, "totalDescuento", d2(f.totalDescuento()));
        Element tci = hijo(inf, "totalConImpuestos");
        for (var t : f.totalesImpuesto()) {
            Element ti = hijo(tci, "totalImpuesto");
            txt(ti, "codigo", "2");
            txt(ti, "codigoPorcentaje", t.codigoPorcentaje());
            txt(ti, "baseImponible", d2(t.baseImponible()));
            txt(ti, "tarifa", t.tarifa().stripTrailingZeros().toPlainString());
            txt(ti, "valor", d2(t.valor()));
        }
        txt(inf, "propina", "0.00");
        txt(inf, "importeTotal", d2(f.importeTotal()));
        txt(inf, "moneda", "DOLAR");
        Element pagos = hijo(inf, "pagos");
        for (var p : f.pagos()) {
            Element pg = hijo(pagos, "pago");
            txt(pg, "formaPago", p.formaPago());
            txt(pg, "total", d2(p.total()));
            if (p.plazo() != null) {
                txt(pg, "plazo", p.plazo().toString());
                txt(pg, "unidadTiempo", p.unidadTiempo() == null ? "dias" : p.unidadTiempo());
            }
        }

        Element dets = hijo(factura, "detalles");
        for (var l : f.lineas()) {
            Element d = hijo(dets, "detalle");
            txt(d, "codigoPrincipal", l.item().codigo());
            txt(d, "descripcion", l.item().descripcion());
            txt(d, "cantidad", d6(l.item().cantidad()));
            txt(d, "precioUnitario", d6(l.item().precioUnitario()));
            txt(d, "descuento", d2(l.descuento()));
            txt(d, "precioTotalSinImpuesto", d2(l.precioTotalSinImpuesto()));
            Element imps = hijo(d, "impuestos");
            Element imp = hijo(imps, "impuesto");
            txt(imp, "codigo", "2");
            txt(imp, "codigoPorcentaje", l.codigoPorcentaje());
            txt(imp, "tarifa", l.tarifa().stripTrailingZeros().toPlainString());
            txt(imp, "baseImponible", d2(l.precioTotalSinImpuesto()));
            txt(imp, "valor", d2(l.valorIva()));
        }

        var adicional = new java.util.LinkedHashMap<String, String>();
        if (c.email() != null && !c.email().isBlank()) adicional.put("Email", c.email());
        if (c.telefono() != null && !c.telefono().isBlank()) adicional.put("Telefono", c.telefono());
        if (f.infoAdicional() != null) adicional.putAll(f.infoAdicional());
        if (!adicional.isEmpty()) {
            Element ia = hijo(factura, "infoAdicional");
            adicional.entrySet().stream().limit(15).forEach(en -> {
                Element ca = txt(ia, "campoAdicional", en.getValue());
                ca.setAttribute("nombre", en.getKey());
            });
        }
        return doc;
    }

    // ---------------- utilidades XML compartidas ----------------

    public static DocumentBuilder nuevoDocumentBuilder() {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);   // evita XXE
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            return f.newDocumentBuilder();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static Document parse(String xml) {
        try {
            return nuevoDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        } catch (Exception ex) {
            throw new IllegalArgumentException("XML mal formado: " + ex.getMessage(), ex);
        }
    }

    public static String aTexto(Document doc, boolean indentar) {
        try {
            Transformer t = TransformerFactory.newInstance().newTransformer();
            t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            t.setOutputProperty(OutputKeys.INDENT, indentar ? "yes" : "no");
            if (indentar) t.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            StringWriter w = new StringWriter();
            t.transform(new DOMSource(doc), new StreamResult(w));
            return w.toString();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static Element hijo(Element padre, String nombre) {
        Element el = padre.getOwnerDocument().createElement(nombre);
        padre.appendChild(el);
        return el;
    }

    private static Element txt(Element padre, String nombre, String valor) {
        Element el = hijo(padre, nombre);
        el.setTextContent(valor);
        return el;
    }

    static String d2(BigDecimal v) { return v.setScale(2, RoundingMode.HALF_UP).toPlainString(); }

    static String d6(BigDecimal v) {
        BigDecimal s = v.stripTrailingZeros();
        if (s.scale() <= 2) return v.setScale(2, RoundingMode.HALF_UP).toPlainString();
        return v.setScale(Math.min(s.scale(), 6), RoundingMode.HALF_UP).toPlainString();
    }
}
