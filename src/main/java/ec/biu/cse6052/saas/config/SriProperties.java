package ec.biu.cse6052.saas.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "sri")
public record SriProperties(String ambiente, String recepcionUrl, String autorizacionUrl, int timeoutSegundos,
                            int intentosAutorizacion, long esperaEntreIntentosMs, boolean simulado) {}
