package br.rtc.comparador.dto.saida;

import java.util.List;
import java.util.Map;

/**
 * Resultado da comparação. Valores monetários e alíquotas vão como texto (precisão integral);
 * o frontend só formata.
 */
public record ComparacaoResponse(
        String id,
        SituacaoLado regular,
        SituacaoLado simples,
        List<LinhaResumo> resumo,
        Conclusao conclusao,
        List<ItemComparado> itens,
        List<String> avisos) {

    /** Valor com o nome do campo de origem na resposta da calculadora. {@code valor} nulo: ausente. */
    public record Valor(String valor, String campo) {
    }

    /**
     * Situação de um lado (regime) como um todo.
     *
     * @param estado CALCULADO, REJEITADO (a API respondeu erro), INDISPONIVEL (sem resposta)
     *               ou NAO_ENVIADO (nenhum item tinha base de cálculo)
     */
    public record SituacaoLado(String estado, Integer status, String titulo, String detalhe, List<Erro> erros) {
    }

    public record Erro(String codigo, String titulo, String detalhe, String ponteiro) {
    }

    /**
     * Linha do resumo. {@code diferenca} = Simples − Regular, quando os dois existem.
     *
     * @param secao DEBITO (tributos da operação), LIQUIDO (débito − créditos das compras),
     *              CLIENTE (crédito gerado para o adquirente) ou DETALHE
     */
    public record LinhaResumo(String rotulo, Valor regular, Valor simples, String diferenca, boolean principal,
            String secao) {
    }

    /**
     * @param maisBarato              REGULAR, SIMPLES ou EMPATE, pelo CBS + IBS líquido
     * @param diferenca               diferença absoluta no CBS + IBS líquido
     * @param creditosInformados      se o usuário informou créditos das compras
     * @param maisCreditoCliente      REGULAR, SIMPLES ou EMPATE: qual nota gera mais crédito ao cliente
     * @param diferencaCreditoCliente diferença absoluta no crédito gerado ao cliente
     */
    public record Conclusao(String maisBarato, String diferenca, boolean creditosInformados,
            String maisCreditoCliente, String diferencaCreditoCliente) {
    }

    public record ItemComparado(
            int numero,
            String ncm,
            String nbs,
            String cClassTrib,
            String cAtivSN,
            Valor baseRegular,
            Valor baseSimples,
            ItemLado regular,
            ItemLado simples,
            String diferenca) {
    }

    /**
     * Resultado de um item em um regime.
     *
     * @param estado   estadoItem devolvido pela calculadora, ou SEM_BASE quando a base unificada falhou
     * @param motivo   por que o item não foi calculado (Simples: motivoEstado.descricao)
     * @param detalhes valores complementares (IBS UF/Mun, pendente/suspenso), rótulo → valor
     * @param memoria  memória de cálculo, tributo → texto
     */
    public record ItemLado(
            String estado,
            Valor base,
            Valor aliquotaCbs,
            Valor cbs,
            Valor aliquotaIbs,
            Valor ibs,
            Valor total,
            String motivo,
            Map<String, Valor> detalhes,
            Map<String, String> memoria,
            List<Erro> erros) {
    }
}
