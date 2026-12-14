package ec.biu.cse6052.saas.controller;

import ec.biu.cse6052.saas.dto.LoginRequest;
import ec.biu.cse6052.saas.dto.LoginResponse;
import ec.biu.cse6052.saas.exception.NegocioException;
import ec.biu.cse6052.saas.model.ClienteSaas;
import ec.biu.cse6052.saas.security.JwtService;
import ec.biu.cse6052.saas.service.ClienteService;
import io.jsonwebtoken.Claims;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "1. Autenticación", description = "Login del cliente y emisión del JSON Web Token")
public class AuthController {
    private final ClienteService clientes;
    private final JwtService jwt;

    public AuthController(ClienteService clientes, JwtService jwt) {
        this.clientes = clientes;
        this.jwt = jwt;
    }

    @PostMapping("/login")
    @SecurityRequirements   // endpoint público
    @Operation(summary = "Inicia sesión y devuelve un JWT Bearer",
            description = "Credenciales de demostración: cliente-demo / 123456 (plan PREMIUM) o cliente-basico / basico2026 (plan BASICO, 3 facturas).")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        ClienteSaas c = clientes.autenticar(req.username(), req.password()).orElseThrow(() ->
                new NegocioException(HttpStatus.UNAUTHORIZED, "CREDENCIALES_INVALIDAS", "Usuario o contraseña incorrectos"));
        var t = jwt.generar(c);
        return new LoginResponse(t.token(), "Bearer", jwt.expiracionSegundos(), t.emitidoEn(), t.expiraEn(),
                c.username(), c.config().tipoCliente(), c.config().plan(), c.disponibles());
    }

    @GetMapping("/perfil")
    @Operation(summary = "Datos del cliente autenticado, claims del token y cuota de su suscripción")
    public Map<String, Object> perfil(Authentication auth) {
        ClienteSaas c = clientes.obtener(auth.getName());
        Claims claims = (Claims) auth.getDetails();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("cliente", c.username());
        out.put("tipoCliente", c.config().tipoCliente());
        out.put("plan", c.config().plan());
        out.put("emisor", c.emisor());
        out.put("cuota", Map.of("total", c.cuota(), "usadas", c.emitidas(), "disponibles", c.disponibles()));
        out.put("token", Map.of("iss", claims.getIssuer(), "sub", claims.getSubject(),
                "iat", claims.getIssuedAt().toInstant(), "exp", claims.getExpiration().toInstant(), "jti", claims.getId()));
        return out;
    }
}
