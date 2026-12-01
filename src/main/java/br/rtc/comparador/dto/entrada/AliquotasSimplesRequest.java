package br.rtc.comparador.dto.entrada;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * Linha de alíquotas efetivas do contribuinte no período (pontos percentuais), por anexo do Simples.
 * A calculadora escolhe o anexo e o par de cada item pelo cAtivSN e pelo fator r.
 *
 * @param fatorR {@code true} = fator r ≥ 28%; {@code false} = inferior; {@code null} = não informado
 *               (a calculadora exige quando algum item tem atividade sujeita ao fator r, VSN-040)
 */
public record AliquotasSimplesRequest(
        Boolean fatorR,
        @Valid @JsonProperty("anexoI") Par anexoI,
        @Valid @JsonProperty("anexoII") Par anexoII,
        @Valid @JsonProperty("anexoIII") ParComIss anexoIII,
        @Valid @JsonProperty("anexoIV") ParComIss anexoIV,
        @Valid @JsonProperty("anexoV") ParComIss anexoV) {

    /** Par de alíquotas. O IBS fica nulo quando o IBS não é recolhido pelo Simples (CRT 2). */
    public record Par(
            @NotNull(message = "informe a alíquota da CBS")
            @DecimalMin(value = "0", message = "não pode ser negativa")
            @DecimalMax(value = "100", message = "deve ser no máximo 100")
            @JsonProperty("pCBSSN")
            BigDecimal pCBSSN,

            @DecimalMin(value = "0", message = "não pode ser negativa")
            @DecimalMax(value = "100", message = "deve ser no máximo 100")
            @JsonProperty("pIBSSN")
            BigDecimal pIBSSN) {
    }

    /** Par com redistribuição do ISS (anexos III a V) e, opcionalmente, o par sem redistribuição. */
    public record ParComIss(
            @NotNull(message = "informe a alíquota da CBS")
            @DecimalMin(value = "0", message = "não pode ser negativa")
            @DecimalMax(value = "100", message = "deve ser no máximo 100")
            @JsonProperty("pCBSSN")
            BigDecimal pCBSSN,

            @DecimalMin(value = "0", message = "não pode ser negativa")
            @DecimalMax(value = "100", message = "deve ser no máximo 100")
            @JsonProperty("pIBSSN")
            BigDecimal pIBSSN,

            @Valid
            Par semRedistribuicaoISS) {
    }

    @JsonIgnore
    @AssertTrue(message = "informe as alíquotas de ao menos um anexo")
    public boolean isAlgumAnexo() {
        return Stream.of(anexoI, anexoII, anexoIII, anexoIV, anexoV).anyMatch(Objects::nonNull);
    }

    /** {@code true} se algum par informado está sem a alíquota do IBS. */
    @JsonIgnore
    public boolean temParSemIbs() {
        return Stream.of(
                        anexoI == null ? null : anexoI.pIBSSN() == null,
                        anexoII == null ? null : anexoII.pIBSSN() == null,
                        semIbs(anexoIII), semIbs(anexoIV), semIbs(anexoV))
                .anyMatch(Boolean.TRUE::equals);
    }

    private static Boolean semIbs(ParComIss p) {
        if (p == null) {
            return null;
        }
        return p.pIBSSN() == null || (p.semRedistribuicaoISS() != null && p.semRedistribuicaoISS().pIBSSN() == null);
    }
}
