package ec.biu.cse6052.saas.service;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Clave de acceso de 49 dígitos (Ficha Técnica SRI):
 * fecha(8) + tipoComprobante(2) + RUC(13) + ambiente(1) + serie(6) + secuencial(9)
 * + código numérico(8) + tipoEmisión(1) + dígito verificador módulo 11(1).
 */
@Service
public class ClaveAccesoService {
    private static final DateTimeFormatter DDMMYYYY = DateTimeFormatter.ofPattern("ddMMyyyy");
    private final SecureRandom random = new SecureRandom();

    public String generar(LocalDate fecha, String codDoc, String ruc, String ambiente, String estab, String ptoEmi,
                          String secuencial, String tipoEmision) {
        String codigoNumerico = String.format("%08d", random.nextInt(100_000_000));
        String base = fecha.format(DDMMYYYY) + codDoc + ruc + ambiente + estab + ptoEmi + secuencial + codigoNumerico + tipoEmision;
        if (base.length() != 48 || !base.chars().allMatch(Character::isDigit)) {
            throw new IllegalArgumentException("Base de clave de acceso inválida: " + base);
        }
        return base + digitoModulo11(base);
    }

    /** Dígito verificador módulo 11 con factores 2..7 de derecha a izquierda. */
    public static int digitoModulo11(String numero) {
        int factor = 2, suma = 0;
        for (int i = numero.length() - 1; i >= 0; i--) {
            suma += (numero.charAt(i) - '0') * factor;
            factor = factor == 7 ? 2 : factor + 1;
        }
        int dv = 11 - (suma % 11);
        if (dv == 11) return 0;
        if (dv == 10) return 1;
        return dv;
    }

    public static boolean esValida(String clave) {
        return clave != null && clave.matches("\\d{49}")
                && digitoModulo11(clave.substring(0, 48)) == clave.charAt(48) - '0';
    }
}
