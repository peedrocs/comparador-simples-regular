package br.rtc.comparador.integracao;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Corpo de {@code POST /calculadora/observabilidade/simples-nacional/nao-assistido}.
 * Valores e alíquotas vão como texto, com precisão integral.
 */
public record SimplesOperacaoPayload(
        String id,
        String versao,
        String data,
        String tpDoc,
        @JsonProperty("CRT") String crt,
        AliquotasEfetivas aliquotasEfetivas,
        List<Item> itens) {

    /** Linha de alíquotas do contribuinte; anexos não informados são omitidos. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AliquotasEfetivas(
            Boolean fatorR,
            Boolean impedimentoSublimite,
            @JsonProperty("anexoI") Par anexoI,
            @JsonProperty("anexoII") Par anexoII,
            @JsonProperty("anexoIII") ParComIss anexoIII,
            @JsonProperty("anexoIV") ParComIss anexoIV,
            @JsonProperty("anexoV") ParComIss anexoV) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Par(@JsonProperty("pCBSSN") String pCBSSN, @JsonProperty("pIBSSN") String pIBSSN) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ParComIss(
            @JsonProperty("pCBSSN") String pCBSSN,
            @JsonProperty("pIBSSN") String pIBSSN,
            Par semRedistribuicaoISS) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Item(
            int numero,
            @JsonProperty("cAtivSN") String cAtivSN,
            @JsonProperty("cClassTrib") String cClassTrib,
            String ncm,
            String nbs,
            String baseCalculo,
            String valorImpostoSeletivo) {
    }
}
