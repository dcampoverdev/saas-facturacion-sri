package ec.biu.cse6052.saas.signature;

import org.apache.xml.security.Init;
import org.apache.xml.security.c14n.Canonicalizer;
import org.apache.xml.security.signature.XMLSignature;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.cert.X509Certificate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Firma XAdES-BES "enveloped" según la Ficha Técnica del SRI (Anexo 4): RSA-SHA1, digest SHA1,
 * canonicalización C14N, con tres referencias: SignedProperties, KeyInfo (certificado) y el
 * comprobante (#comprobante). Replica la estructura que genera la librería Java recomendada por el SRI.
 */
@Component
public class XadesBesSigner {
    static final String DS = "http://www.w3.org/2000/09/xmldsig#";
    static final String ETSI = "http://uri.etsi.org/01903/v1.3.2#";
    private static final String C14N = "http://www.w3.org/TR/2001/REC-xml-c14n-20010315";
    private static final String RSA_SHA1 = "http://www.w3.org/2000/09/xmldsig#rsa-sha1";
    private static final String SHA1 = "http://www.w3.org/2000/09/xmldsig#sha1";
    private static final String ENVELOPED = "http://www.w3.org/2000/09/xmldsig#enveloped-signature";

    static { Init.init(); }

    /** Agrega el nodo ds:Signature como último hijo de la raíz del comprobante. */
    public void firmar(Document doc, CertificadoService.Credencial cred) throws Exception {
        Element raiz = doc.getDocumentElement();
        raiz.setIdAttribute("id", true);
        X509Certificate cert = cred.certificado();

        // 1) Digest del comprobante (transformación enveloped: se calcula antes de insertar la firma)
        String digestComprobante = sha1(c14n(raiz));

        int n = ThreadLocalRandom.current().nextInt(100000, 999999);
        String sigId = "Signature" + n;
        String signedInfoId = "Signature-SignedInfo" + rnd();
        String signedPropsRefId = "SignedPropertiesID" + rnd();
        String comprobanteRefId = "Reference-ID-" + rnd();
        String certId = "Certificate" + rnd();
        String signedPropsId = sigId + "-SignedProperties" + rnd();
        String objectId = sigId + "-Object" + rnd();
        String sigValueId = "SignatureValue" + rnd();

        Element signature = ds(doc, "Signature");
        signature.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:ds", DS);
        signature.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:etsi", ETSI);
        signature.setAttribute("Id", sigId);

        // SignedInfo
        Element signedInfo = add(signature, ds(doc, "SignedInfo"));
        signedInfo.setAttribute("Id", signedInfoId);
        add(signedInfo, ds(doc, "CanonicalizationMethod")).setAttribute("Algorithm", C14N);
        add(signedInfo, ds(doc, "SignatureMethod")).setAttribute("Algorithm", RSA_SHA1);
        Element refProps = referencia(doc, signedInfo, signedPropsRefId, "#" + signedPropsId, "http://uri.etsi.org/01903#SignedProperties", false);
        Element refCert = referencia(doc, signedInfo, null, "#" + certId, null, false);
        Element refComp = referencia(doc, signedInfo, comprobanteRefId, "#comprobante", null, true);
        refComp.getElementsByTagNameNS(DS, "DigestValue").item(0).setTextContent(digestComprobante);

        // SignatureValue (se completa al final)
        Element sigValue = add(signature, ds(doc, "SignatureValue"));
        sigValue.setAttribute("Id", sigValueId);

        // KeyInfo: certificado + clave pública RSA
        Element keyInfo = add(signature, ds(doc, "KeyInfo"));
        keyInfo.setAttribute("Id", certId);
        Element x509Data = add(keyInfo, ds(doc, "X509Data"));
        add(x509Data, ds(doc, "X509Certificate")).setTextContent(b64(cert.getEncoded()));
        Element rsa = add(add(keyInfo, ds(doc, "KeyValue")), ds(doc, "RSAKeyValue"));
        RSAPublicKey pub = (RSAPublicKey) cert.getPublicKey();
        add(rsa, ds(doc, "Modulus")).setTextContent(b64(sinSigno(pub.getModulus())));
        add(rsa, ds(doc, "Exponent")).setTextContent(b64(sinSigno(pub.getPublicExponent())));

        // Object / QualifyingProperties / SignedProperties (XAdES-BES)
        Element object = add(signature, ds(doc, "Object"));
        object.setAttribute("Id", objectId);
        Element qp = add(object, etsi(doc, "QualifyingProperties"));
        qp.setAttribute("Target", "#" + sigId);
        Element sp = add(qp, etsi(doc, "SignedProperties"));
        sp.setAttribute("Id", signedPropsId);
        sp.setIdAttribute("Id", true);
        Element ssp = add(sp, etsi(doc, "SignedSignatureProperties"));
        add(ssp, etsi(doc, "SigningTime")).setTextContent(OffsetDateTime.now(ZoneId.of("America/Guayaquil"))
                .truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        Element certEl = add(add(ssp, etsi(doc, "SigningCertificate")), etsi(doc, "Cert"));
        Element certDigest = add(certEl, etsi(doc, "CertDigest"));
        add(certDigest, ds(doc, "DigestMethod")).setAttribute("Algorithm", SHA1);
        add(certDigest, ds(doc, "DigestValue")).setTextContent(b64(MessageDigest.getInstance("SHA-1").digest(cert.getEncoded())));
        Element issuerSerial = add(certEl, etsi(doc, "IssuerSerial"));
        add(issuerSerial, ds(doc, "X509IssuerName")).setTextContent(cert.getIssuerX500Principal().getName());
        add(issuerSerial, ds(doc, "X509SerialNumber")).setTextContent(cert.getSerialNumber().toString());
        Element sdop = add(sp, etsi(doc, "SignedDataObjectProperties"));
        Element dof = add(sdop, etsi(doc, "DataObjectFormat"));
        dof.setAttribute("ObjectReference", "#" + comprobanteRefId);
        add(dof, etsi(doc, "Description")).setTextContent("contenido comprobante");
        add(dof, etsi(doc, "MimeType")).setTextContent("text/xml");

        // Insertar la firma en el documento: los digest siguientes se calculan en su contexto final
        raiz.appendChild(signature);
        keyInfo.setIdAttribute("Id", true);

        refProps.getElementsByTagNameNS(DS, "DigestValue").item(0).setTextContent(sha1(c14n(sp)));
        refCert.getElementsByTagNameNS(DS, "DigestValue").item(0).setTextContent(sha1(c14n(keyInfo)));

        // 2) Firma RSA-SHA1 del SignedInfo canonicalizado
        Signature rsaSha1 = Signature.getInstance("SHA1withRSA");
        rsaSha1.initSign(cred.clave());
        rsaSha1.update(c14n(signedInfo));
        sigValue.setTextContent(b64(rsaSha1.sign()));
    }

    /** Verifica criptográficamente la firma (referencias + SignatureValue) con Apache Santuario. */
    public boolean verificar(Document doc) throws Exception {
        Element raiz = doc.getDocumentElement();
        raiz.setIdAttribute("id", true);
        Element sig = (Element) doc.getElementsByTagNameNS(DS, "Signature").item(0);
        if (sig == null) return false;
        var props = doc.getElementsByTagNameNS(ETSI, "SignedProperties");
        for (int i = 0; i < props.getLength(); i++) ((Element) props.item(i)).setIdAttribute("Id", true);
        ((Element) sig.getElementsByTagNameNS(DS, "KeyInfo").item(0)).setIdAttribute("Id", true);
        XMLSignature xs = new XMLSignature(sig, "", false);
        X509Certificate cert = xs.getKeyInfo().getX509Certificate();
        return cert != null && xs.checkSignatureValue(cert);
    }

    // ---------------- utilidades ----------------

    private static Element referencia(Document doc, Element signedInfo, String id, String uri, String type, boolean enveloped) {
        Element ref = add(signedInfo, ds(doc, "Reference"));
        if (id != null) ref.setAttribute("Id", id);
        if (type != null) ref.setAttribute("Type", type);
        ref.setAttribute("URI", uri);
        if (enveloped) {
            Element tr = add(ref, ds(doc, "Transforms"));
            add(tr, ds(doc, "Transform")).setAttribute("Algorithm", ENVELOPED);
        }
        add(ref, ds(doc, "DigestMethod")).setAttribute("Algorithm", SHA1);
        add(ref, ds(doc, "DigestValue"));
        return ref;
    }

    private static byte[] c14n(Node node) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Canonicalizer.getInstance(Canonicalizer.ALGO_ID_C14N_OMIT_COMMENTS).canonicalizeSubtree(node, out);
        return out.toByteArray();
    }

    private static String sha1(byte[] data) throws Exception {
        return b64(MessageDigest.getInstance("SHA-1").digest(data));
    }

    private static byte[] sinSigno(BigInteger v) {
        byte[] b = v.toByteArray();
        if (b.length > 1 && b[0] == 0) return java.util.Arrays.copyOfRange(b, 1, b.length);
        return b;
    }

    private static String b64(byte[] b) { return Base64.getEncoder().encodeToString(b); }

    private static int rnd() { return ThreadLocalRandom.current().nextInt(100000, 999999); }

    private static Element ds(Document d, String n) { return d.createElementNS(DS, "ds:" + n); }

    private static Element etsi(Document d, String n) { return d.createElementNS(ETSI, "etsi:" + n); }

    private static Element add(Element padre, Element hijo) { padre.appendChild(hijo); return hijo; }
}
