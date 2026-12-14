package ec.biu.cse6052.saas.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @Schema(example = "cliente-demo") @NotBlank String username,
        @Schema(example = "123456") @NotBlank String password) {}
