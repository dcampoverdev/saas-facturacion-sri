package ec.biu.cse6052.saas.model;

import ec.biu.cse6052.saas.config.SaasProperties;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Estado en memoria de un cliente suscrito: cuota consumida y secuencial de facturas. */
public class ClienteSaas {
    private final SaasProperties.Cliente config;
    private final AtomicInteger facturasEmitidas = new AtomicInteger();
    private final AtomicLong secuencial;

    public ClienteSaas(SaasProperties.Cliente config) {
        this.config = config;
        this.secuencial = new AtomicLong(Math.max(1, config.secuencialInicial()) - 1);
    }

    public SaasProperties.Cliente config() { return config; }
    public String username() { return config.username(); }
    public SaasProperties.Emisor emisor() { return config.emisor(); }
    public int cuota() { return config.cuotaFacturas(); }
    public int emitidas() { return facturasEmitidas.get(); }
    public int disponibles() { return Math.max(0, cuota() - emitidas()); }

    /** Reserva una factura de la cuota; devuelve false si ya no hay cupo. */
    public boolean consumirCuota() {
        while (true) {
            int actual = facturasEmitidas.get();
            if (actual >= cuota()) return false;
            if (facturasEmitidas.compareAndSet(actual, actual + 1)) return true;
        }
    }

    public void devolverCuota() { facturasEmitidas.decrementAndGet(); }

    public long siguienteSecuencial() { return secuencial.incrementAndGet(); }
}
