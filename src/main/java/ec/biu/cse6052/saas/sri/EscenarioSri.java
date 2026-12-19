package ec.biu.cse6052.saas.sri;

/**
 * Cómo se resuelven la recepción y la autorización del SRI.
 * REAL llama a los web services de pruebas; los demás son respuestas simuladas que solo se
 * aceptan cuando el servicio corre con sri.simulado=true (demostración de los cuatro estados).
 */
public enum EscenarioSri {
    REAL,
    AUTORIZADO,       // RECIBIDA -> AUTORIZADO
    NO_AUTORIZADO,    // RECIBIDA -> NO AUTORIZADO (mensaje 39 firma inválida)
    DEVUELTA,         // DEVUELTA en la recepción (mensaje 43 clave registrada)
    EN_PROCESO        // RECIBIDA, autorización aún en proceso (la siguiente consulta la autoriza)
}
