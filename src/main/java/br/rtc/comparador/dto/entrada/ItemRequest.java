package br.rtc.comparador.dto.entrada;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Item da operação. NCM (bem) ou NBS (serviço), nunca os dois.
 */
public record ItemRequest(
        @Pattern(regexp = "\\d{8}", message = "deve ter 8 dígitos")
        String ncm,

        @Pattern(regexp = "\\d{9}", message = "deve ter 9 dígitos")
        String nbs,

        @NotNull(message = "informe o cClassTrib")
        @Pattern(regexp = "\\d{6}", message = "deve ter 6 dígitos")
        @JsonProperty("cClassTrib")
        String cClassTrib,

        @NotNull(message = "informe o CST")
        @Pattern(regexp = "\\d{3}", message = "deve ter 3 dígitos")
        String cst,

        @NotNull(message = "informe a atividade do Simples (cAtivSN)")
        @Pattern(regexp = "\\d{2}", message = "deve ter 2 dígitos")
        @JsonProperty("cAtivSN")
        String cAtivSN,

        @NotNull(message = "informe os valores da nota")
        @Valid
        ComponentesNotaRequest componentes) {

    @JsonIgnore
    @AssertTrue(message = "informe NCM (bem) ou NBS (serviço), mas não os dois")
    public boolean isNcmOuNbs() {
        return (ncm == null) != (nbs == null);
    }

    /** Natureza exigida pela base de cálculo unificada: NCM indica bem, NBS indica serviço. */
    @JsonIgnore
    public String natureza() {
        return ncm != null ? "bem" : "servico";
    }
}
