package ec.biu.cse6052.saas.service;

import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXParseException;

import javax.xml.XMLConstants;
import javax.xml.transform.dom.DOMSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** Valida el XML contra el XSD oficial del SRI factura_V2.1.0.xsd (incluye xmldsig-core-schema.xsd). */
@Service
public class XsdValidatorService {
    private final Schema schema;

    public XsdValidatorService() throws Exception {
        SchemaFactory sf = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
        sf.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        sf.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "all"); // solo se cargan XSD propios del classpath
        URL xsd = getClass().getResource("/xsd/factura_V2.1.0.xsd");
        this.schema = sf.newSchema(xsd);
    }

    /** Devuelve la lista de errores de validación (vacía si el XML es válido). */
    public List<String> validar(Document doc) {
        List<String> errores = new ArrayList<>();
        try {
            Validator v = schema.newValidator();
            v.setErrorHandler(new ErrorHandler() {
                public void warning(SAXParseException e) { }
                public void error(SAXParseException e) { errores.add(formato(e)); }
                public void fatalError(SAXParseException e) { errores.add(formato(e)); }
            });
            v.validate(new DOMSource(doc));
        } catch (Exception e) {
            if (errores.isEmpty()) errores.add(e.getMessage());
        }
        return errores;
    }

    private static String formato(SAXParseException e) {
        return (e.getLineNumber() > 0 ? "línea " + e.getLineNumber() + ": " : "") + e.getMessage();
    }
}
