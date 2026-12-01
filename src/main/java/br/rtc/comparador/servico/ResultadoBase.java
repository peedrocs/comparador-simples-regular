package br.rtc.comparador.servico;

import java.math.BigDecimal;
import java.util.List;

import br.rtc.comparador.dto.saida.ComparacaoResponse.Erro;

/**
 * Bases de um item devolvidas pela base de cálculo unificada. Sem erros, {@code baseRG} e
 * {@code baseSN} estão preenchidas com 2 casas.
 */
public record ResultadoBase(int numero, BigDecimal baseRG, BigDecimal baseSN, List<String> avisos, List<Erro> erros) {

    public boolean ok() {
        return erros.isEmpty();
    }
}
