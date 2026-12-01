package br.rtc.comparador.servico;

import static br.rtc.comparador.cliente.LeitorJson.decimal;
import static br.rtc.comparador.cliente.LeitorJson.texto;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import br.rtc.comparador.cliente.RespostaApi;
import br.rtc.comparador.dto.entrada.ComparacaoRequest;
import br.rtc.comparador.dto.entrada.ItemRequest;
import br.rtc.comparador.dto.saida.ComparacaoResponse;
import br.rtc.comparador.dto.saida.ComparacaoResponse.Conclusao;
import br.rtc.comparador.dto.saida.ComparacaoResponse.Erro;
import br.rtc.comparador.dto.saida.ComparacaoResponse.ItemComparado;
import br.rtc.comparador.dto.saida.ComparacaoResponse.ItemLado;
import br.rtc.comparador.dto.saida.ComparacaoResponse.LinhaResumo;
import br.rtc.comparador.dto.saida.ComparacaoResponse.SituacaoLado;
import br.rtc.comparador.dto.saida.ComparacaoResponse.Valor;
import tools.jackson.databind.JsonNode;

/**
 * Transforma as respostas das calculadoras na comparação exibida. Não chama nada externo.
 *
 * <p>Os totais vêm das próprias calculadoras; o comparador só soma CBS + IBS e subtrai
 * (Simples − Regular), sempre em {@link BigDecimal}.
 */
public final class MontadorComparacao {

    static final String CALCULADO = "CALCULADO";
    static final String REJEITADO = "REJEITADO";
    static final String INDISPONIVEL = "INDISPONIVEL";
    static final String NAO_ENVIADO = "NAO_ENVIADO";
    static final String SEM_BASE = "SEM_BASE";
    static final String AUSENTE_NA_RESPOSTA = "AUSENTE_NA_RESPOSTA";

    private static final String TOT_REG = "/total/tribCalc/IBSCBSTot";

    /** Estados de item que entram nos totais de cada calculadora. */
    private static final List<String> ESTADOS_TOTAL_REGULAR = List.of("CALCULADO", "CALCULO_SIMULADO");
    private static final List<String> ESTADOS_TOTAL_SIMPLES = List.of("CALCULADO");
    private static final String ITEM_REG = "/tribCalc/IBSCBS/gIBSCBS";

    /** Valores de {@code x-warning-dados-simulados} (TipoWarningDadosSimulados do regime regular). */
    private static final Map<String, String> AVISOS_DADOS_SIMULADOS = Map.of(
            "1", "CASO_GERAL",
            "2", "CASO_COMPRAS_GOVERNAMENTAIS",
            "3", "CASO_IMPOSTO_SELETIVO",
            "4", "CASO_COMPRAS_GOVERNAMENTAIS_IS",
            "5", "CASO_ALIQUOTAS_FICTICIAS",
            "6", "CASO_CALCULOS_SIMULADOS");

    private MontadorComparacao() {
    }

    /**
     * @param regular resposta do regime regular, ou {@code null} se não foi chamado
     * @param simples resposta do Simples Nacional, ou {@code null} se não foi chamado
     */
    public static ComparacaoResponse montar(String id, ComparacaoRequest req, List<ResultadoBase> bases,
            RespostaApi regular, RespostaApi simples) {

        SituacaoLado situacaoRegular = situacao(regular);
        SituacaoLado situacaoSimples = situacao(simples);
        JsonNode corpoRegular = CALCULADO.equals(situacaoRegular.estado()) ? regular.corpo() : null;
        JsonNode corpoSimples = CALCULADO.equals(situacaoSimples.estado()) ? simples.corpo() : null;

        List<LinhaResumo> resumo = resumo(req, corpoRegular, corpoSimples);
        List<ItemComparado> itens = itens(req, bases, corpoRegular, corpoSimples);
        List<String> avisos = avisos(req, bases, regular, corpoSimples);

        // Totais só são comparáveis se os dois regimes calcularam exatamente os mesmos itens.
        List<Integer> soEmUmLado = corpoRegular == null || corpoSimples == null ? List.of() : itens.stream()
                .filter(i -> entraNoTotal(i.regular(), ESTADOS_TOTAL_REGULAR)
                        != entraNoTotal(i.simples(), ESTADOS_TOTAL_SIMPLES))
                .map(ItemComparado::numero)
                .toList();
        Conclusao conclusao = soEmUmLado.isEmpty() ? conclusao(req, resumo, corpoRegular, corpoSimples) : null;
        if (!soEmUmLado.isEmpty()) {
            avisos.add(0, "Os totais não são comparáveis: o(s) item(ns) " + soEmUmLado
                    + " foram calculados em só um dos regimes. Corrija esses itens para ver qual regime sai mais barato.");
        }

        return new ComparacaoResponse(id, situacaoRegular, situacaoSimples, resumo, conclusao, itens, avisos);
    }

    // ---------------------------------------------------------------- situação de cada lado

    static SituacaoLado situacao(RespostaApi resposta) {
        if (resposta == null) {
            return new SituacaoLado(NAO_ENVIADO, null, "Não enviado",
                    "Nenhum item tinha base de cálculo para enviar a esta calculadora.", List.of());
        }
        if (resposta.falha() != null) {
            return new SituacaoLado(INDISPONIVEL, null, "Calculadora indisponível", resposta.falha(), List.of());
        }
        if (resposta.sucesso()) {
            return new SituacaoLado(CALCULADO, resposta.status(), null, null, List.of());
        }
        JsonNode corpo = resposta.corpo();
        if (corpo == null) {
            return new SituacaoLado(REJEITADO, resposta.status(), "Resposta inesperada",
                    "A calculadora respondeu HTTP " + resposta.status() + " sem corpo JSON.", List.of());
        }
        return new SituacaoLado(REJEITADO, resposta.status(), texto(corpo, "/title"), texto(corpo, "/detail"),
                erros(corpo));
    }

    /** Erros no padrão das calculadoras: lista {@code errors} (problem+json global) ou {@code erros} (item). */
    static List<Erro> erros(JsonNode no) {
        if (no == null) {
            return List.of();
        }
        JsonNode lista = no.has("errors") ? no.get("errors") : no.get("erros");
        if (lista == null || !lista.isArray()) {
            return List.of();
        }
        List<Erro> erros = new ArrayList<>();
        for (JsonNode e : lista) {
            erros.add(new Erro(texto(e, "/code"), texto(e, "/title"), texto(e, "/detail"), texto(e, "/pointer")));
        }
        return erros;
    }

    // ---------------------------------------------------------------- resumo

    static final String DEBITO = "DEBITO";
    static final String LIQUIDO = "LIQUIDO";
    static final String CLIENTE = "CLIENTE";
    static final String DETALHE = "DETALHE";

    static final String ROTULO_LIQUIDO = "CBS + IBS líquido";
    static final String ROTULO_CREDITO_CLIENTE = "Crédito para o cliente (se ele for do regime regular)";

    private static List<LinhaResumo> resumo(ComparacaoRequest req, JsonNode reg, JsonNode sn) {
        Valor regBase = valor(reg, TOT_REG + "/vBCIBSCBS");
        Valor regCbs = valor(reg, TOT_REG + "/gCBS/vCBS");
        Valor regIbs = valor(reg, TOT_REG + "/gIBS/vIBS");
        Valor snBase = valor(sn, "/total/vBC");
        Valor snCbs = valor(sn, "/total/vCBSSNtot");
        Valor snIbs = valor(sn, "/total/vIBSSNtot");

        Valor regDebito = soma(regCbs, regIbs);
        Valor snDebito = soma(snCbs, snIbs);

        List<LinhaResumo> linhas = new ArrayList<>();
        linhas.add(linha("Base de cálculo", regBase, snBase, false, DEBITO));
        linhas.add(linha("CBS", regCbs, snCbs, false, DEBITO));
        linhas.add(linha("IBS", regIbs, snIbs, false, DEBITO));
        linhas.add(linha("CBS + IBS (débito)", regDebito, snDebito, false, DEBITO));

        // Créditos das compras: só abatem no regime regular.
        BigDecimal creditos = req.creditosEntrada() == null ? BigDecimal.ZERO : req.creditosEntrada().total();
        Valor regCreditos = new Valor(reg == null ? null : creditos.negate().toPlainString(),
                "informado no formulário (créditos de CBS/IBS das compras)");
        Valor snCreditos = new Valor(null, "não se aplica: no Simples, a empresa não aproveita créditos das compras");
        linhas.add(linha("Créditos das compras", regCreditos, snCreditos, false, LIQUIDO));
        Valor regLiquido = new Valor(
                regDebito.valor() == null ? null : new BigDecimal(regDebito.valor()).subtract(creditos).toPlainString(),
                "CBS + IBS (débito) − créditos das compras");
        Valor snLiquido = new Valor(snDebito.valor(), "CBS + IBS (débito); sem créditos das compras no Simples");
        linhas.add(linha(ROTULO_LIQUIDO, regLiquido, snLiquido, true, LIQUIDO));

        // Crédito que a nota gera para um cliente do regime regular.
        linhas.add(linha(ROTULO_CREDITO_CLIENTE,
                new Valor(regDebito.valor(), "CBS + IBS destacados na nota (regime regular)"),
                new Valor(snDebito.valor(), "CBS + IBS devidos pelo Simples (vCBSSNtot + vIBSSNtot)"),
                false, CLIENTE));

        linhas.add(linha("IBS estadual (UF)", valor(reg, TOT_REG + "/gIBS/gIBSUF/vIBSUF"), naoSeAplica(), false,
                DETALHE));
        linhas.add(linha("IBS municipal", valor(reg, TOT_REG + "/gIBS/gIBSMun/vIBSMun"), naoSeAplica(), false,
                DETALHE));
        linhas.add(linha("Receita bruta do Simples", naoSeAplica(), valor(sn, "/total/vRBSNtot"), false, DETALHE));

        Valor cbsPend = valor(sn, "/total/vCBSSNtotPendSusp");
        Valor ibsPend = valor(sn, "/total/vIBSSNtotPendSusp");
        if (naoZero(cbsPend)) {
            linhas.add(linha("CBS pendente/suspensa", naoSeAplica(), cbsPend, false, DETALHE));
        }
        if (naoZero(ibsPend)) {
            linhas.add(linha("IBS pendente/suspenso", naoSeAplica(), ibsPend, false, DETALHE));
        }
        return linhas;
    }

    private static Conclusao conclusao(ComparacaoRequest req, List<LinhaResumo> resumo, JsonNode reg,
            JsonNode sn) {
        if (reg == null || sn == null) {
            return null;
        }
        LinhaResumo liquido = linhaPorRotulo(resumo, ROTULO_LIQUIDO);
        LinhaResumo cliente = linhaPorRotulo(resumo, ROTULO_CREDITO_CLIENTE);
        if (liquido.regular().valor() == null || liquido.simples().valor() == null) {
            return null;
        }
        BigDecimal r = new BigDecimal(liquido.regular().valor());
        BigDecimal s = new BigDecimal(liquido.simples().valor());
        // Imposto: menor é melhor. Crédito ao cliente: maior é melhor para ele.
        String maisBarato = qualMenor(r, s);
        BigDecimal cr = new BigDecimal(cliente.regular().valor());
        BigDecimal cs = new BigDecimal(cliente.simples().valor());
        String maisCredito = switch (qualMenor(cr, cs)) {
            case "REGULAR" -> "SIMPLES";
            case "SIMPLES" -> "REGULAR";
            default -> "EMPATE";
        };
        boolean creditosInformados = req.creditosEntrada() != null
                && req.creditosEntrada().total().signum() != 0;
        return new Conclusao(maisBarato, s.subtract(r).abs().toPlainString(), creditosInformados,
                maisCredito, cs.subtract(cr).abs().toPlainString());
    }

    /** REGULAR se o valor do regular é menor, SIMPLES se o do Simples é menor, EMPATE se iguais. */
    private static String qualMenor(BigDecimal regular, BigDecimal simples) {
        int cmp = simples.compareTo(regular);
        return cmp < 0 ? "SIMPLES" : cmp > 0 ? "REGULAR" : "EMPATE";
    }

    private static LinhaResumo linhaPorRotulo(List<LinhaResumo> resumo, String rotulo) {
        return resumo.stream().filter(l -> l.rotulo().equals(rotulo)).findFirst().orElseThrow();
    }

    // ---------------------------------------------------------------- itens

    private static boolean entraNoTotal(ItemLado lado, List<String> estados) {
        return lado != null && estados.contains(lado.estado());
    }

    private static List<ItemComparado> itens(ComparacaoRequest req, List<ResultadoBase> bases,
            JsonNode reg, JsonNode sn) {
        List<ItemComparado> itens = new ArrayList<>();
        for (int i = 0; i < req.itens().size(); i++) {
            ItemRequest item = req.itens().get(i);
            ResultadoBase base = bases.get(i);
            int numero = base.numero();

            ItemLado ladoRegular;
            ItemLado ladoSimples;
            if (!base.ok()) {
                ladoRegular = semBase(base);
                ladoSimples = semBase(base);
            } else {
                ladoRegular = reg == null ? null : itemRegular(objeto(reg, numero));
                ladoSimples = sn == null ? null : itemSimples(objeto(sn, numero), resolucao(sn, numero));
            }

            itens.add(new ItemComparado(
                    numero, item.ncm(), item.nbs(), item.cClassTrib(), item.cAtivSN(),
                    new Valor(plano(base.baseRG()), "base-calculo-unificada: baseRG"),
                    new Valor(plano(base.baseSN()), "base-calculo-unificada: baseSN"),
                    ladoRegular, ladoSimples,
                    diferenca(ladoRegular == null ? null : ladoRegular.total(),
                            ladoSimples == null ? null : ladoSimples.total())));
        }
        return itens;
    }

    private static ItemLado semBase(ResultadoBase base) {
        return new ItemLado(SEM_BASE, null, null, null, null, null, null,
                "A base de cálculo unificada falhou para este item; ele não foi enviado às calculadoras.",
                Map.of(), Map.of(), base.erros());
    }

    /** Objeto da resposta com {@code nObj} igual ao número do item enviado. */
    private static JsonNode objeto(JsonNode corpo, int numero) {
        JsonNode objetos = corpo.get("objetos");
        if (objetos != null && objetos.isArray()) {
            for (JsonNode o : objetos) {
                JsonNode nObj = o.get("nObj");
                if (nObj != null && nObj.asInt() == numero) {
                    return o;
                }
            }
        }
        return null;
    }

    private static ItemLado itemRegular(JsonNode o) {
        if (o == null) {
            return ausente();
        }
        Valor cbs = valor(o, ITEM_REG + "/gCBS/vCBS");
        Valor ibs = valor(o, ITEM_REG + "/vIBS");

        Map<String, Valor> detalhes = new LinkedHashMap<>();
        detalhes.put("IBS estadual (UF)", valor(o, ITEM_REG + "/gIBSUF/vIBSUF"));
        detalhes.put("IBS municipal", valor(o, ITEM_REG + "/gIBSMun/vIBSMun"));
        detalhes.put("Alíquota IBS UF", aliquotaEfetiva(o, ITEM_REG + "/gIBSUF", "pIBSUF"));
        detalhes.put("Alíquota IBS Mun", aliquotaEfetiva(o, ITEM_REG + "/gIBSMun", "pIBSMun"));
        detalhes.values().removeIf(v -> v.valor() == null);

        Map<String, String> memoria = new LinkedHashMap<>();
        putSeExiste(memoria, "CBS", texto(o, "/tribCalc/IBSCBS/memoriaCalculo/cbs"));
        putSeExiste(memoria, "IBS UF", texto(o, "/tribCalc/IBSCBS/memoriaCalculo/ibsUF"));
        putSeExiste(memoria, "IBS Mun", texto(o, "/tribCalc/IBSCBS/memoriaCalculo/ibsMun"));

        return new ItemLado(
                texto(o, "/estadoItem"),
                valor(o, ITEM_REG + "/vBC"),
                aliquotaEfetiva(o, ITEM_REG + "/gCBS", "pCBS"),
                cbs,
                aliquotaIbsRegular(o),
                ibs,
                soma(cbs, ibs),
                null,
                detalhes,
                memoria,
                erros(o));
    }

    /** Resolução das alíquotas do item ({@code resolucaoAliquotas.itens[]}, casada por {@code numero}). */
    private static JsonNode resolucao(JsonNode corpo, int numero) {
        JsonNode itens = corpo.at("/resolucaoAliquotas/itens");
        if (itens.isArray()) {
            for (JsonNode r : itens) {
                if (r.path("numero").asInt() == numero) {
                    return r;
                }
            }
        }
        return null;
    }

    private static ItemLado itemSimples(JsonNode o, JsonNode resolucao) {
        if (o == null) {
            return ausente();
        }
        Valor cbs = valor(o, "/tribCalc/vCBSSN");
        Valor ibs = valor(o, "/tribCalc/vIBSSN");

        Map<String, Valor> detalhes = new LinkedHashMap<>();
        detalhes.put("Receita bruta do item", valor(o, "/tribCalc/vRBSNitem"));
        Valor cbsPend = valor(o, "/tribCalc/vCBSPendSusp");
        Valor ibsPend = valor(o, "/tribCalc/vIBSPendSusp");
        if (naoZero(cbsPend)) {
            detalhes.put("CBS pendente/suspensa", cbsPend);
        }
        if (naoZero(ibsPend)) {
            detalhes.put("IBS pendente/suspenso", ibsPend);
        }
        if (resolucao != null) {
            String anexo = texto(resolucao, "/anexoAplicado");
            if (anexo != null) {
                detalhes.put("Anexo aplicado", new Valor(anexo, "resolucaoAliquotas.itens[].anexoAplicado"));
            }
            String regra = texto(resolucao, "/regraAliquota");
            if (regra != null) {
                String tipo = texto(resolucao, "/tipoAliquota");
                detalhes.put("Regra da alíquota", new Valor(tipo == null ? regra : regra + " (" + tipo + ")",
                        "resolucaoAliquotas.itens[].regraAliquota"));
            }
        }
        String tpRBSN = texto(o, "/tribCalc/tpRBSNDescricao");
        if (tpRBSN != null) {
            detalhes.put("Tipo de receita", new Valor(tpRBSN, "tribCalc.tpRBSNDescricao"));
        }
        detalhes.values().removeIf(v -> v.valor() == null);

        Map<String, String> memoria = new LinkedHashMap<>();
        putSeExiste(memoria, "CBS", texto(o, "/tribCalc/memoriaCalculo/cbs"));
        putSeExiste(memoria, "IBS", texto(o, "/tribCalc/memoriaCalculo/ibs"));

        return new ItemLado(
                texto(o, "/estadoItem"),
                valor(o, "/tribCalc/vBC"),
                valor(o, "/tribCalc/pCBSSN"),
                cbs,
                valor(o, "/tribCalc/pIBSSN"),
                ibs,
                soma(cbs, ibs),
                motivoSimples(o, resolucao),
                detalhes,
                memoria,
                erros(o));
    }

    /** Motivo do estado do item; na falta dele, o desfecho da resolução das alíquotas quando não resolvida. */
    private static String motivoSimples(JsonNode o, JsonNode resolucao) {
        String motivo = texto(o, "/motivoEstado/descricao");
        if (motivo != null || resolucao == null) {
            return motivo;
        }
        String desfecho = texto(resolucao, "/motivo");
        String anexo = texto(resolucao, "/anexoAplicado");
        if (desfecho == null || "RESOLVIDA".equals(desfecho)) {
            return null;
        }
        return switch (desfecho) {
            case "ANEXO_SEM_ALIQUOTA" -> "Faltam as alíquotas do Anexo " + anexo
                    + " no formulário (a atividade do item usa esse anexo).";
            case "FATOR_R_AUSENTE" -> "A atividade depende do fator r: informe-o nas alíquotas do Simples.";
            case "ATIVIDADE_SEM_ANEXO" -> "Atividade sem anexo (alíquotas zero).";
            default -> "Resolução das alíquotas: " + desfecho + ".";
        };
    }

    private static ItemLado ausente() {
        return new ItemLado(AUSENTE_NA_RESPOSTA, null, null, null, null, null, null,
                "A calculadora não devolveu este item.", Map.of(), Map.of(), List.of());
    }

    /** Alíquota efetiva quando há redução ({@code gRed.pAliqEfet}); senão, a nominal. */
    private static Valor aliquotaEfetiva(JsonNode o, String grupo, String campoNominal) {
        Valor efetiva = valor(o, grupo + "/gRed/pAliqEfet");
        return efetiva.valor() != null ? efetiva : valor(o, grupo + "/" + campoNominal);
    }

    private static Valor aliquotaIbsRegular(JsonNode o) {
        Valor uf = aliquotaEfetiva(o, ITEM_REG + "/gIBSUF", "pIBSUF");
        Valor mun = aliquotaEfetiva(o, ITEM_REG + "/gIBSMun", "pIBSMun");
        Valor soma = soma(uf, mun);
        return new Valor(soma.valor(), uf.campo() + " + " + mun.campo());
    }

    // ---------------------------------------------------------------- avisos

    private static List<String> avisos(ComparacaoRequest req, List<ResultadoBase> bases, RespostaApi regular,
            JsonNode corpoSimples) {
        List<String> avisos = new ArrayList<>();
        for (ResultadoBase b : bases) {
            b.avisos().forEach(a -> avisos.add("Item " + b.numero() + " (base de cálculo): " + a));
        }
        if (regular != null && regular.avisoDadosSimulados() != null) {
            String codigo = regular.avisoDadosSimulados();
            avisos.add("Regime regular: cálculo com dados simulados (x-warning-dados-simulados = " + codigo
                    + AVISOS_DADOS_SIMULADOS.getOrDefault(codigo, "").transform(n -> n.isEmpty() ? "" : ", " + n)
                    + "). Em 2027 isso é esperado: as alíquotas nominais são as informadas no formulário.");
        }
        if (corpoSimples != null) {
            corpoSimples.at("/resolucaoAliquotas/avisos").forEach(a -> avisos.add("Simples: " + a.asString()));
            for (JsonNode r : corpoSimples.at("/resolucaoAliquotas/itens")) {
                r.path("avisos").forEach(a -> avisos.add(
                        "Item " + r.path("numero").asInt() + " (alíquotas do Simples): " + a.asString()));
            }
        }
        if ("2".equals(req.crt()) && corpoSimples != null) {
            avisos.add("CRT 2 (excesso de sublimite): a calculadora do Simples não devolve IBS, "
                    + "então o total CBS + IBS do Simples contém só a CBS.");
        }
        return avisos;
    }

    // ---------------------------------------------------------------- utilitários

    /** Valor no ponteiro; o campo de origem é o ponteiro em notação de pontos. */
    static Valor valor(JsonNode raiz, String ponteiro) {
        String campo = ponteiro.substring(1).replace('/', '.');
        return new Valor(plano(decimal(raiz, ponteiro)), campo);
    }

    private static Valor naoSeAplica() {
        return new Valor(null, "não se aplica");
    }

    private static LinhaResumo linha(String rotulo, Valor regular, Valor simples, boolean principal,
            String secao) {
        return new LinhaResumo(rotulo, regular, simples, diferenca(regular, simples), principal, secao);
    }

    /** Soma dos valores presentes; {@code null} se nenhum estiver presente. */
    static Valor soma(Valor a, Valor b) {
        List<BigDecimal> presentes = Stream.of(a, b)
                .filter(Objects::nonNull)
                .map(Valor::valor)
                .filter(Objects::nonNull)
                .map(BigDecimal::new)
                .toList();
        String total = presentes.isEmpty() ? null
                : presentes.stream().reduce(BigDecimal.ZERO, BigDecimal::add).toPlainString();
        String campo = (a == null ? "?" : a.campo()) + " + " + (b == null ? "?" : b.campo());
        return new Valor(total, campo);
    }

    /** Simples − Regular, ou {@code null} se algum faltar. */
    static String diferenca(Valor regular, Valor simples) {
        if (regular == null || simples == null || regular.valor() == null || simples.valor() == null) {
            return null;
        }
        return new BigDecimal(simples.valor()).subtract(new BigDecimal(regular.valor())).toPlainString();
    }

    private static boolean naoZero(Valor v) {
        return v.valor() != null && new BigDecimal(v.valor()).signum() != 0;
    }

    private static String plano(BigDecimal v) {
        return v == null ? null : v.toPlainString();
    }

    private static void putSeExiste(Map<String, String> mapa, String chave, String valor) {
        if (valor != null && !valor.isBlank()) {
            mapa.put(chave, valor);
        }
    }
}
