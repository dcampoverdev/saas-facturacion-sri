package ec.biu.cse6052.saas.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Parámetros del JWT definidos en application.yml / variables de entorno. */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String secret, long expiration, String issuer) {
    public JwtProperties {
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("jwt.secret debe tener al menos 32 caracteres");
        }
    }
}
