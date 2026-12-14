package ec.biu.cse6052.saas.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * JSON de la factura tal como lo envía el ERP del cliente. Los datos del emisor salen de la
 * suscripción del cliente (token), y los totales e IVA los calcula el SaaS.
 */
@Schema(description = "Factura enviada por el ERP del cliente")
public record FacturaRequest(
        @Schema(description = "Secuencial de 9 dígitos; si se omite lo asigna el SaaS", example = "000000458")
        @Pattern(regexp = "\\d{1,9}", message = "debe tener entre 1 y 9 dígitos") String secuencial,

        @Schema(description = "Fecha de emisión (yyyy-MM-dd); por defecto hoy en Ecuador", example = "2026-12-14")
        LocalDate fechaEmision,

        @NotNull @Valid Comprador comprador,

        @NotEmpty(message = "debe incluir al menos un ítem") @Size(max = 200) @Valid List<Item> items,

        @Valid List<Pago> pagos,

        @Schema(description = "Campos adicionales (máx. 15)", example = "{\"Email\":\"mflopez@correo-ejemplo.ec\"}")
        @Size(max = 15) Map<@NotBlank @Size(max = 300) String, @NotBlank @Size(max = 300) String> infoAdicional) {

    public record Comprador(
            @Schema(description = "04 RUC, 05 cédula, 06 pasaporte, 07 consumidor final, 08 id. exterior", example = "05")
            @NotBlank @Pattern(regexp = "0[4-8]", message = "debe ser 04, 05, 06, 07 u 08") String tipoIdentificacion,
            @Schema(example = "1712345675") @NotBlank @Size(max = 20) String identificacion,
            @Schema(example = "MARIA FERNANDA LOPEZ TORRES") @NotBlank @Size(max = 300) String razonSocial,
            @Schema(example = "Calle Los Pinos E5-45, Cumbaya, Quito") @Size(max = 300) String direccion,
            @Schema(example = "mflopez@correo-ejemplo.ec") @Email @Size(max = 300) String email,
            @Schema(example = "0991234567") @Size(max = 300) String telefono) {}

    public record Item(
            @Schema(example = "P001") @NotBlank @Size(max = 25) String codigo,
            @Schema(example = "Laptop 14 pulgadas Core i7 16GB RAM") @NotBlank @Size(max = 300) String descripcion,
            @Schema(example = "2") @NotNull @Positive @Digits(integer = 12, fraction = 6) BigDecimal cantidad,
            @Schema(example = "650.00") @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 6) BigDecimal precioUnitario,
            @Schema(example = "0.00") @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal descuento,
            @Schema(description = "Código de porcentaje IVA SRI: 0=0%, 2=12%, 3=14%, 4=15%, 5=5%, 6=no objeto, 7=exento, 8=8%, 10=13%",
                    example = "4")
            @Pattern(regexp = "0|2|3|4|5|6|7|8|10", message = "código de IVA no soportado") String codigoPorcentajeIva) {}

    public record Pago(
            @Schema(description = "Forma de pago SRI (01 efectivo, 16 débito, 19 tarjeta crédito, 20 otros con sist. financiero)",
                    example = "19")
            @NotBlank @Pattern(regexp = "01|15|16|17|18|19|20|21", message = "forma de pago SRI no válida") String formaPago,
            @Schema(example = "1760.08") @NotNull @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal total,
            @Schema(example = "30") @Positive Integer plazo,
            @Schema(example = "dias") @Size(max = 10) String unidadTiempo) {}
}
