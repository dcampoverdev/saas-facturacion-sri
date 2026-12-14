package ec.biu.cse6052.saas.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import ec.biu.cse6052.saas.exception.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;

/** Estandariza la respuesta 401 cuando el JWT falta, es inválido, expiró o el cliente no existe. */
@Component
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {
    private static final Map<String, String> MENSAJES = Map.of(
            "TOKEN_AUSENTE", "Se requiere el encabezado Authorization: Bearer <token>",
            "TOKEN_FORMATO_INVALIDO", "El encabezado Authorization debe tener el formato Bearer <token>",
            "TOKEN_EXPIRADO", "El token JWT expiró; inicie sesión nuevamente en /api/v1/auth/login",
            "TOKEN_INVALIDO", "El token JWT no es válido (firma, emisor o formato incorrectos)",
            "CLIENTE_NO_EXISTE", "El cliente indicado en el token no existe");

    private final ObjectMapper mapper;

    public JwtAuthenticationEntryPoint(ObjectMapper mapper) { this.mapper = mapper; }

    @Override
    public void commence(HttpServletRequest req, HttpServletResponse res, AuthenticationException ex) throws IOException {
        Object attr = req.getAttribute(JwtAuthenticationFilter.ATTR_ERROR);
        String codigo = attr == null ? "TOKEN_AUSENTE" : attr.toString();
        res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        res.setHeader("WWW-Authenticate", "Bearer error=\"invalid_token\"");
        mapper.writeValue(res.getOutputStream(),
                ApiError.of(401, "Unauthorized", codigo, MENSAJES.getOrDefault(codigo, "No autorizado"), req.getRequestURI(), null));
    }
}
