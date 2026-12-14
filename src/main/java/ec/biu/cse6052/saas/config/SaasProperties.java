package ec.biu.cse6052.saas.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/** Clientes suscritos al SaaS (sin base de datos: definidos en configuración). */
@ConfigurationProperties(prefix = "saas")
public record SaasProperties(List<Cliente> clientes) {

    public record Cliente(String username, String password, String tipoCliente, String plan,
                          int cuotaFacturas, long secuencialInicial, Emisor emisor) {}

    public record Emisor(String ruc, String razonSocial, String nombreComercial, String dirMatriz,
                         String dirEstablecimiento, String estab, String ptoEmi, String obligadoContabilidad) {
        public Emisor {
            if (ruc == null || !ruc.matches("\\d{10}001")) throw new IllegalStateException("RUC del emisor inválido: " + ruc);
            if (estab == null || !estab.matches("\\d{3}")) throw new IllegalStateException("estab debe tener 3 dígitos (use comillas en YAML): " + estab);
            if (ptoEmi == null || !ptoEmi.matches("\\d{3}")) throw new IllegalStateException("pto-emi debe tener 3 dígitos (use comillas en YAML): " + ptoEmi);
        }
    }
}
