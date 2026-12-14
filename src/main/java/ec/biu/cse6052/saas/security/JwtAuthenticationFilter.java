package ec.biu.cse6052.saas.security;

import ec.biu.cse6052.saas.service.ClienteService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Extrae el token del encabezado "Authorization: Bearer ...", lo valida y verifica que el
 * cliente (sub) exista. Si falla, deja el motivo en la petición para que el
 * JwtAuthenticationEntryPoint responda un 401 estandarizado.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    public static final String ATTR_ERROR = "jwt.error";

    private final JwtService jwtService;
    private final ClienteService clienteService;

    public JwtAuthenticationFilter(JwtService jwtService, ClienteService clienteService) {
        this.jwtService = jwtService;
        this.clienteService = clienteService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String header = req.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            if (header != null) req.setAttribute(ATTR_ERROR, "TOKEN_FORMATO_INVALIDO");
            chain.doFilter(req, res);
            return;
        }
        String token = header.substring(7).trim();
        try {
            Claims claims = jwtService.validar(token);
            String sub = claims.getSubject();
            if (clienteService.buscar(sub).isEmpty()) {
                req.setAttribute(ATTR_ERROR, "CLIENTE_NO_EXISTE");
            } else {
                String plan = String.valueOf(claims.get(JwtService.CLAIM_PLAN));
                var auth = new UsernamePasswordAuthenticationToken(sub, null,
                        List.of(new SimpleGrantedAuthority("ROLE_CLIENTE"), new SimpleGrantedAuthority("PLAN_" + plan)));
                auth.setDetails(claims);
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
        } catch (ExpiredJwtException e) {
            req.setAttribute(ATTR_ERROR, "TOKEN_EXPIRADO");
        } catch (JwtException | IllegalArgumentException e) {
            req.setAttribute(ATTR_ERROR, "TOKEN_INVALIDO");
        }
        chain.doFilter(req, res);
    }
}
