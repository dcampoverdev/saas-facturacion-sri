package ec.biu.cse6052.saas.service;

import ec.biu.cse6052.saas.config.SaasProperties;
import ec.biu.cse6052.saas.exception.NegocioException;
import ec.biu.cse6052.saas.model.ClienteSaas;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Directorio de clientes del SaaS (fijos, sin base de datos, como permite la consigna). */
@Service
public class ClienteService {
    private final Map<String, ClienteSaas> clientes = new LinkedHashMap<>();

    public ClienteService(SaasProperties props) {
        props.clientes().forEach(c -> clientes.put(c.username(), new ClienteSaas(c)));
    }

    public Optional<ClienteSaas> autenticar(String username, String password) {
        ClienteSaas c = clientes.get(username);
        if (c == null || password == null) return Optional.empty();
        boolean ok = MessageDigest.isEqual(c.config().password().getBytes(StandardCharsets.UTF_8),
                password.getBytes(StandardCharsets.UTF_8));
        return ok ? Optional.of(c) : Optional.empty();
    }

    public Optional<ClienteSaas> buscar(String username) {
        return Optional.ofNullable(clientes.get(username));
    }

    public ClienteSaas obtener(String username) {
        return buscar(username).orElseThrow(() ->
                new NegocioException(HttpStatus.UNAUTHORIZED, "CLIENTE_NO_EXISTE", "El cliente del token no existe"));
    }
}
