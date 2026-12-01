package br.rtc.comparador.servico;

import static br.rtc.comparador.cliente.LeitorJson.decimal;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.IntStream;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import br.rtc.comparador.cliente.CalculadorasClient;
import br.rtc.comparador.cliente.RespostaApi;
import br.rtc.comparador.dto.entrada.ComparacaoRequest;
import br.rtc.comparador.dto.entrada.ItemRequest;
import br.rtc.comparador.dto.saida.ComparacaoResponse;
import br.rtc.comparador.dto.saida.ComparacaoResponse.Erro;
import br.rtc.comparador.dto.saida.ComparacaoResponse.SituacaoLado;
import br.rtc.comparador.servico.MapeadorPayloads.ItemComBase;
import tools.jackson.databind.JsonNode;

/**
 * Orquestra a comparação: bases de cada item (base unificada), depois as duas calculadoras
 * em paralelo, depois a montagem do resultado.
 */
@Service
public class ComparadorService {

    private final CalculadorasClient client;
    private final Executor executor;

    public ComparadorService(CalculadorasClient client, @Qualifier("executorCalculadoras") Executor executorCalculadoras) {
        this.client = client;
        this.executor = executorCalculadoras;
    }

    public ComparacaoResponse comparar(ComparacaoRequest req) {
        String id = UUID.randomUUID().toString().replace("-", "");

        List<CompletableFuture<ResultadoBase>> futurasBases = IntStream.range(0, req.itens().size())
                .mapToObj(i -> CompletableFuture.supplyAsync(
                        () -> calcularBase(i + 1, req, req.itens().get(i)), executor))
                .toList();
        List<ResultadoBase> bases = futurasBases.stream().map(CompletableFuture::join).toList();

        List<ItemComBase> calculaveis = new ArrayList<>();
        for (int i = 0; i < bases.size(); i++) {
            ResultadoBase b = bases.get(i);
            if (b.ok()) {
                calculaveis.add(new ItemComBase(b.numero(), req.itens().get(i), b.baseRG(), b.baseSN()));
            }
        }

        RespostaApi regular = null;
        RespostaApi simples = null;
        if (!calculaveis.isEmpty()) {
            CompletableFuture<RespostaApi> futuraRegular = CompletableFuture.supplyAsync(
                    () -> client.regimeRegular(MapeadorPayloads.regimeRegular(id, req, calculaveis)), executor);
            CompletableFuture<RespostaApi> futuraSimples = CompletableFuture.supplyAsync(
                    () -> client.simplesNacional(MapeadorPayloads.simplesNacional(id, req, calculaveis)), executor);
            regular = futuraRegular.join();
            simples = futuraSimples.join();
        }

        return MontadorComparacao.montar(id, req, bases, regular, simples);
    }

    private ResultadoBase calcularBase(int numero, ComparacaoRequest req, ItemRequest item) {
        RespostaApi resposta = client.baseUnificada(MapeadorPayloads.baseUnificada(req, item));
        if (!resposta.sucesso()) {
            SituacaoLado situacao = MontadorComparacao.situacao(resposta);
            List<Erro> erros = new ArrayList<>(situacao.erros());
            if (erros.isEmpty()) {
                erros.add(new Erro(null, situacao.titulo(), situacao.detalhe(), null));
            }
            return new ResultadoBase(numero, null, null, List.of(), erros);
        }

        JsonNode corpo = resposta.corpo();
        BigDecimal baseRG = decimal(corpo, "/baseRG");
        BigDecimal baseSN = decimal(corpo, "/baseSN");
        List<String> avisos = new ArrayList<>();
        JsonNode lista = corpo.get("avisos");
        if (lista != null && lista.isArray()) {
            lista.forEach(a -> avisos.add(a.asString()));
        }

        if (baseRG == null || baseSN == null) {
            return new ResultadoBase(numero, null, null, avisos, List.of(new Erro(null, "Base ausente",
                    "A base de cálculo unificada não devolveu baseRG e baseSN.", null)));
        }
        try {
            return new ResultadoBase(numero, MapeadorPayloads.duasCasas(baseRG), MapeadorPayloads.duasCasas(baseSN),
                    avisos, List.of());
        } catch (ArithmeticException e) {
            return new ResultadoBase(numero, null, null, avisos, List.of(new Erro(null, "Base com mais de 2 casas",
                    "A base unificada devolveu baseRG=" + baseRG.toPlainString() + " e baseSN="
                            + baseSN.toPlainString() + "; o comparador não arredonda valores das calculadoras.",
                    null)));
        }
    }
}
