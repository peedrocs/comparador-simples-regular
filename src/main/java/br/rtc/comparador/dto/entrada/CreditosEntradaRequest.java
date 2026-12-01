package br.rtc.comparador.dto.entrada;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;

/**
 * Créditos de CBS/IBS das compras (insumos, mercadorias para revenda...) atribuíveis a esta operação,
 * em reais. Só abatem o imposto no regime regular: no Simples a empresa não aproveita esses créditos.
 * Campos nulos valem zero.
 */
public record CreditosEntradaRequest(
        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        BigDecimal cbs,

        @DecimalMin(value = "0", message = "não pode ser negativo")
        @Digits(integer = 13, fraction = 2, message = "até 13 dígitos inteiros e 2 casas decimais")
        BigDecimal ibs) {

    public BigDecimal total() {
        BigDecimal c = cbs == null ? BigDecimal.ZERO : cbs;
        BigDecimal i = ibs == null ? BigDecimal.ZERO : ibs;
        return c.add(i);
    }
}
