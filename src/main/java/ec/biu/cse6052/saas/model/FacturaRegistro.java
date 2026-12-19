package ec.biu.cse6052.saas.model;

import ec.biu.cse6052.saas.dto.FacturaResponse;
import ec.biu.cse6052.saas.dto.MensajeSri;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Factura procesada, guardada en memoria (el SaaS no usa base de datos). */
public class FacturaRegistro {
    public final String cliente;
    public final String claveAcceso;
    public final String numero;
    public final BigDecimal importeTotal;
    public final String comprador;
    public final OffsetDateTime creadaEn = OffsetDateTime.now();
    public final List<FacturaResponse.Etapa> etapas = new ArrayList<>();
    public volatile ec.biu.cse6052.saas.sri.EscenarioSri escenario = ec.biu.cse6052.saas.sri.EscenarioSri.REAL;
    public volatile String xmlFirmado;
    public volatile String estado;
    public volatile String estadoRecepcion;
    public volatile String estadoAutorizacion;
    public volatile String numeroAutorizacion;
    public volatile String fechaAutorizacion;
    public volatile String ambienteAutorizacion;
    public volatile List<MensajeSri> mensajesSri = List.of();

    public FacturaRegistro(String cliente, String claveAcceso, String numero, BigDecimal importeTotal, String comprador) {
        this.cliente = cliente;
        this.claveAcceso = claveAcceso;
        this.numero = numero;
        this.importeTotal = importeTotal;
        this.comprador = comprador;
    }

    public synchronized void etapa(String nombre, String resultado, String detalle) {
        etapas.add(new FacturaResponse.Etapa(etapas.size() + 1, nombre, resultado, detalle));
    }
}
