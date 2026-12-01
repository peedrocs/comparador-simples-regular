package br.rtc.comparador.integracao;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Corpo de {@code POST /calculadora/base-calculo/base-calculo-unificada} (regime regular).
 * Os componentes ficam no mesmo nível dos demais campos (JSON plano).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record BaseUnificadaPayload(
        int anoFatoGerador,
        int tipoDocumento,
        String natureza,
        @JsonProperty("vProd") BigDecimal vProd,
        @JsonProperty("vFrete") BigDecimal vFrete,
        @JsonProperty("vSeg") BigDecimal vSeg,
        @JsonProperty("vOutro") BigDecimal vOutro,
        @JsonProperty("vDesc") BigDecimal vDesc,
        @JsonProperty("vICMS") BigDecimal vICMS,
        @JsonProperty("vFCP") BigDecimal vFCP,
        @JsonProperty("vICMSUFDest") BigDecimal vICMSUFDest,
        @JsonProperty("vFCPUFDest") BigDecimal vFCPUFDest,
        @JsonProperty("vICMSMono") BigDecimal vICMSMono,
        @JsonProperty("vII") BigDecimal vII) {
}
