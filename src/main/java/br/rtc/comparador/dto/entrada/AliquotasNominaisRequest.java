package br.rtc.comparador.dto.entrada;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * Alíquotas nominais (%) do regime regular, obrigatórias a partir de 2027. Valem para todos os itens.
 */
public record AliquotasNominaisRequest(
        @NotNull(message = "informe a alíquota nominal da CBS")
        @DecimalMin(value = "0", message = "não pode ser negativa")
        @DecimalMax(value = "100", message = "deve ser no máximo 100")
        BigDecimal cbs,

        @NotNull(message = "informe a alíquota nominal do IBS estadual")
        @DecimalMin(value = "0", message = "não pode ser negativa")
        @DecimalMax(value = "100", message = "deve ser no máximo 100")
        BigDecimal ibsUf,

        @NotNull(message = "informe a alíquota nominal do IBS municipal")
        @DecimalMin(value = "0", message = "não pode ser negativa")
        @DecimalMax(value = "100", message = "deve ser no máximo 100")
        BigDecimal ibsMun) {
}
