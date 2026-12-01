package br.rtc.comparador.dto.entrada;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/**
 * Valores do item na nota, enviados à base de cálculo unificada do regime regular,
 * que devolve a base de cada regime. Formato 13v2. Só {@code vProd} é obrigatório.
 * O Imposto Seletivo (vIS) fica fora desta versão.
 */
public record ComponentesNotaRequest(
        @NotNull(message = "informe o valor do produto/serviço")
        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        @JsonProperty("vProd")
        BigDecimal vProd,

        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        @JsonProperty("vFrete")
        BigDecimal vFrete,

        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        @JsonProperty("vSeg")
        BigDecimal vSeg,

        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        @JsonProperty("vOutro")
        BigDecimal vOutro,

        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        @JsonProperty("vDesc")
        BigDecimal vDesc,

        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        @JsonProperty("vICMS")
        BigDecimal vICMS,

        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        @JsonProperty("vFCP")
        BigDecimal vFCP,

        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        @JsonProperty("vICMSUFDest")
        BigDecimal vICMSUFDest,

        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        @JsonProperty("vFCPUFDest")
        BigDecimal vFCPUFDest,

        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        @JsonProperty("vICMSMono")
        BigDecimal vICMSMono,

        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        @JsonProperty("vII")
        BigDecimal vII) {
}
