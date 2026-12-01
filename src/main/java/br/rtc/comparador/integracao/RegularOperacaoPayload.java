package br.rtc.comparador.integracao;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Corpo de {@code POST /calculadora/observabilidade/regime-geral} (regime regular).
 * Valores e alíquotas vão como número.
 */
public record RegularOperacaoPayload(
        String id,
        String versao,
        String dhFatoGerador,
        long municipio,
        String uf,
        int tpDoc,
        List<Item> itens) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(
            int numero,
            String ncm,
            String nbs,
            String cst,
            @JsonProperty("cClassTrib") String cClassTrib,
            BigDecimal baseCalculo,
            AliquotasNominais aliquotasNominais) {
    }

    public record AliquotasNominais(BigDecimal cbs, BigDecimal ibsEstadual, BigDecimal ibsMunicipal) {
    }
}
