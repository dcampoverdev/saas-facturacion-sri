package ec.biu.cse6052.saas;

import org.springframework.boot.SpringApplication;
import java.util.Locale;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * SaaS de facturación electrónica para el SRI de Ecuador.
 * Flujo: JSON del ERP -> validación -> XML factura v2.1.0 -> XSD -> firma XAdES-BES
 * -> recepción SRI (pruebas) -> autorización -> RIDE PDF. Todos los endpoints de negocio
 * están protegidos con JSON Web Tokens.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class SaasFacturacionApplication {
    public static void main(String[] args) {
        Locale.setDefault(Locale.of("es", "EC"));   // mensajes de validación en español
        SpringApplication.run(SaasFacturacionApplication.class, args);
    }
}
