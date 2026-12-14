package ec.biu.cse6052.saas.signature;

import ec.biu.cse6052.saas.config.FirmaProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Collections;

/**
 * Carga el certificado de firma electrónica en formato PKCS#12 (.p12). La firma real del
 * cliente se inyecta en la nube como variable secreta FIRMA_P12_BASE64; si no existe, se usa
 * un certificado AUTOFIRMADO de prueba incluido en el proyecto (el SRI no lo reconocerá).
 */
@Service
public class CertificadoService {
    private static final Logger log = LoggerFactory.getLogger(CertificadoService.class);

    public record Credencial(PrivateKey clave, X509Certificate certificado, boolean deprueba) {}

    private final Credencial credencial;

    public CertificadoService(FirmaProperties props) throws Exception {
        boolean deprueba = props.p12Base64() == null || props.p12Base64().isBlank();
        KeyStore ks = KeyStore.getInstance("PKCS12");
        char[] pwd = (deprueba ? props.p12PruebaPassword() : props.p12Password()).toCharArray();
        try (InputStream in = deprueba ? new ClassPathResource(props.p12Classpath()).getInputStream()
                : new ByteArrayInputStream(Base64.getMimeDecoder().decode(props.p12Base64()))) {
            ks.load(in, pwd);
        }
        Credencial elegida = null;
        for (String alias : Collections.list(ks.aliases())) {
            if (!ks.isKeyEntry(alias)) continue;
            X509Certificate cert = (X509Certificate) ks.getCertificate(alias);
            PrivateKey key = (PrivateKey) ks.getKey(alias, pwd);
            boolean[] ku = cert.getKeyUsage();
            boolean firmaDigital = ku == null || ku[0] || ku[1];  // digitalSignature / nonRepudiation
            if (key != null && firmaDigital) { elegida = new Credencial(key, cert, deprueba); break; }
        }
        if (elegida == null) throw new IllegalStateException("El .p12 no contiene una clave privada apta para firmar");
        this.credencial = elegida;
        log.info("Certificado de firma cargado: {} (prueba autofirmada: {}), vence {}",
                elegida.certificado().getSubjectX500Principal().getName(), deprueba, elegida.certificado().getNotAfter());
    }

    public Credencial credencial() { return credencial; }
}
