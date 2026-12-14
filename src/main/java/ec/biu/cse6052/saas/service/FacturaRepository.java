package ec.biu.cse6052.saas.service;

import ec.biu.cse6052.saas.model.FacturaRegistro;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Almacenamiento en memoria de las facturas emitidas (se pierde al reiniciar el servicio). */
@Repository
public class FacturaRepository {
    private final Map<String, FacturaRegistro> porClave = new ConcurrentHashMap<>();

    public void guardar(FacturaRegistro r) { porClave.put(r.claveAcceso, r); }

    public Optional<FacturaRegistro> buscar(String cliente, String clave) {
        return Optional.ofNullable(porClave.get(clave)).filter(r -> r.cliente.equals(cliente));
    }

    public List<FacturaRegistro> listar(String cliente) {
        return porClave.values().stream().filter(r -> r.cliente.equals(cliente))
                .sorted(Comparator.comparing((FacturaRegistro r) -> r.creadaEn).reversed()).toList();
    }
}
