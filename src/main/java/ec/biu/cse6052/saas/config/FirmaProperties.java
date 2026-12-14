package ec.biu.cse6052.saas.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "firma")
public record FirmaProperties(String p12Base64, String p12Password, String p12PruebaPassword, String p12Classpath) {}
