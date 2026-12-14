package ec.biu.cse6052.saas.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.oned.Code128Writer;
import org.apache.fop.apps.FOUserAgent;
import org.apache.fop.apps.Fop;
import org.apache.fop.apps.FopFactory;
import org.apache.xmlgraphics.util.MimeConstants;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.xml.transform.Templates;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.sax.SAXResult;
import javax.xml.transform.stream.StreamSource;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.net.URI;
import java.util.Base64;

/** Genera el RIDE en PDF: XML de la factura -> XSLT (ride-factura.xsl) -> XSL-FO -> Apache FOP -> PDF. */
@Service
public class RidePdfService {
    private final FopFactory fopFactory = FopFactory.newInstance(URI.create("classpath:/"));
    private final Templates plantilla;

    public RidePdfService() throws Exception {
        TransformerFactory tf = TransformerFactory.newInstance();
        this.plantilla = tf.newTemplates(new StreamSource(getClass().getResourceAsStream("/xsl/ride-factura.xsl")));
    }

    public byte[] generar(String xmlFactura, String estado, String numeroAutorizacion, String fechaAutorizacion,
                          String leyenda, String claveAcceso) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FOUserAgent ua = fopFactory.newFOUserAgent();
        ua.setProducer("SaaS Facturacion CSE6052");
        Fop fop = fopFactory.newFop(MimeConstants.MIME_PDF, ua, out);
        Transformer t = plantilla.newTransformer();
        t.setParameter("estado", estado == null ? "" : estado);
        t.setParameter("numeroAutorizacion", numeroAutorizacion == null ? "" : numeroAutorizacion);
        t.setParameter("fechaAutorizacion", fechaAutorizacion == null ? "" : fechaAutorizacion);
        t.setParameter("leyenda", leyenda == null ? "" : leyenda);
        t.setParameter("codigoBarras", "data:image/png;base64," + codigoBarras(claveAcceso));
        t.transform(new StreamSource(new StringReader(xmlFactura)), new SAXResult(fop.getDefaultHandler()));
        return out.toByteArray();
    }

    /** Código de barras Code128 de la clave de acceso como PNG en Base64. */
    static String codigoBarras(String texto) throws Exception {
        BitMatrix m = new Code128Writer().encode(texto, BarcodeFormat.CODE_128, 800, 110);
        BufferedImage img = new BufferedImage(m.getWidth(), m.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
        for (int x = 0; x < m.getWidth(); x++)
            for (int y = 0; y < m.getHeight(); y++)
                img.setRGB(x, y, m.get(x, y) ? 0x000000 : 0xFFFFFF);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(img, "png", png);
        return Base64.getEncoder().encodeToString(png.toByteArray());
    }
}
