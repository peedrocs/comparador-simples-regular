package br.rtc.comparador.dto.entrada;

import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Operação informada pelo usuário: uma empresa do Simples Nacional emitindo NF-e/NFC-e.
 */
public record ComparacaoRequest(
        @NotNull(message = "informe a data do fato gerador")
        LocalDate data,

        @NotNull(message = "informe o tipo de documento")
        @Pattern(regexp = "55|65", message = "deve ser 55 (NF-e) ou 65 (NFC-e)")
        String tpDoc,

        @NotNull(message = "informe o CRT")
        @Pattern(regexp = "[12]", message = "deve ser 1 (Simples Nacional) ou 2 (excesso de sublimite)")
        String crt,

        @NotNull(message = "informe a UF")
        @Pattern(regexp = "[A-Z]{2}", message = "deve ter 2 letras maiúsculas")
        String uf,

        @NotNull(message = "informe o município")
        @Pattern(regexp = "\\d{7}", message = "deve ser o código IBGE com 7 dígitos")
        String municipio,

        @NotNull(message = "informe as alíquotas nominais do regime regular")
        @Valid
        AliquotasNominaisRequest aliquotasNominais,

        @NotNull(message = "informe as alíquotas efetivas do Simples")
        @Valid
        AliquotasSimplesRequest aliquotasSimples,

        /** Opcional: sem créditos informados, o líquido do regime regular é igual ao débito. */
        @Valid
        CreditosEntradaRequest creditosEntrada,

        @NotEmpty(message = "informe ao menos um item")
        List<@NotNull @Valid ItemRequest> itens) {

    /** As duas calculadoras só calculam o IBS/CBS deste cenário a partir de 2027. */
    public static final LocalDate DATA_MINIMA = LocalDate.of(2027, 1, 1);

    @JsonIgnore
    @AssertTrue(message = "o comparador só aceita datas a partir de 01/01/2027")
    public boolean isDataSuportada() {
        return data == null || !data.isBefore(DATA_MINIMA);
    }

    /** Com CRT 1 o IBS é recolhido pelo Simples, então todo par de alíquotas precisa do pIBSSN. */
    @JsonIgnore
    @AssertTrue(message = "com CRT 1, informe a alíquota do IBS (pIBSSN) em todos os anexos preenchidos")
    public boolean isIbsSimplesInformado() {
        return !"1".equals(crt) || aliquotasSimples == null || !aliquotasSimples.temParSemIbs();
    }

    /** O impedimento por sublimite da linha de alíquotas acompanha o CRT 2 (excesso de sublimite). */
    @JsonIgnore
    public boolean impedimentoSublimite() {
        return "2".equals(crt);
    }
}
