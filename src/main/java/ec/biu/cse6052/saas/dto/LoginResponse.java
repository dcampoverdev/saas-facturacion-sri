package ec.biu.cse6052.saas.dto;

import java.time.Instant;

public record LoginResponse(String accessToken, String tokenType, long expiresIn, Instant emitidoEn, Instant expiraEn,
                            String cliente, String tipoCliente, String plan, int cuotaDisponible) {}
