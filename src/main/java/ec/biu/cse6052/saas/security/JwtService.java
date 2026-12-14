package ec.biu.cse6052.saas.security;

import ec.biu.cse6052.saas.config.JwtProperties;
import ec.biu.cse6052.saas.model.ClienteSaas;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/** Emite y valida los JSON Web Tokens (HS512). */
@Service
public class JwtService {
    public static final String CLAIM_TIPO_CLIENTE = "tipoCliente";
    public static final String CLAIM_PLAN = "plan";
    public static final String CLAIM_RUC = "ruc";

    private final JwtProperties props;
    private final SecretKey key;

    public JwtService(JwtProperties props) {
        this.props = props;
        // Clave HMAC de 512 bits derivada del secreto configurado (SHA-512), requerida por HS512
        this.key = Keys.hmacShaKeyFor(sha512(props.secret()));
    }

    public record TokenEmitido(String token, Instant emitidoEn, Instant expiraEn) {}

    public TokenEmitido generar(ClienteSaas cliente) {
        Instant ahora = Instant.now();
        Instant exp = ahora.plusSeconds(props.expiration());
        String token = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(props.issuer())                       // emisor
                .subject(cliente.username())                  // sujeto: cliente
                .issuedAt(Date.from(ahora))                   // emitido
                .expiration(Date.from(exp))                   // expira
                .claim(CLAIM_TIPO_CLIENTE, cliente.config().tipoCliente())
                .claim(CLAIM_PLAN, cliente.config().plan())
                .claim(CLAIM_RUC, cliente.emisor().ruc())
                .signWith(key, Jwts.SIG.HS512)
                .compact();
        return new TokenEmitido(token, ahora, exp);
    }

    /** Valida firma, emisor y expiración; lanza JwtException si el token no es válido. */
    public Claims validar(String token) throws JwtException {
        Jws<Claims> jws = Jwts.parser().verifyWith(key).requireIssuer(props.issuer()).build().parseSignedClaims(token);
        return jws.getPayload();
    }

    private static byte[] sha512(String s) {
        try {
            return java.security.MessageDigest.getInstance("SHA-512").digest(s.getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public long expiracionSegundos() { return props.expiration(); }
}
