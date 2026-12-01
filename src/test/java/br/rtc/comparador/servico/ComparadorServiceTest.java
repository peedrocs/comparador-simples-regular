package br.rtc.comparador.servico;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import br.rtc.comparador.Dados;
import br.rtc.comparador.cliente.CalculadorasClient;
import br.rtc.comparador.cliente.LeitorJson;
import br.rtc.comparador.dto.entrada.CreditosEntradaRequest;
import br.rtc.comparador.dto.saida.ComparacaoResponse;
import br.rtc.comparador.dto.saida.ComparacaoResponse.LinhaResumo;

class ComparadorServiceTest {

    private static final String BASE = "http://regular/api/calculadora/base-calculo/base-calculo-unificada";
    private static final String REGULAR = "http://regular/api/calculadora/observabilidade/regime-geral";
    private static final String SIMPLES = "http://simples/api/calculadora/observabilidade/simples-nacional/nao-assistido";

    private MockRestServiceServer servidor;
    private ComparadorService service;

    @BeforeEach
    void configurar() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
        CalculadorasClient client = new CalculadorasClient(
                builder.clone().baseUrl("http://regular/api").build(),
                builder.clone().baseUrl("http://simples/api").build(),
                new LeitorJson());
        service = new ComparadorService(client, Runnable::run);
    }

    @Test
    void comparaTotaisEIndicaRegimeMaisBarato() {
        servidor.expect(requestTo(BASE)).andRespond(json("fixtures/base-200.json"));
        servidor.expect(requestTo(REGULAR)).andRespond(json("fixtures/regular-200.json")
                .header("x-warning-dados-simulados", "6"));
        servidor.expect(requestTo(SIMPLES)).andRespond(json("fixtures/simples-200.json"));

        ComparacaoResponse r = service.comparar(Dados.requisicao());

        assertThat(r.regular().estado()).isEqualTo("CALCULADO");
        assertThat(r.simples().estado()).isEqualTo("CALCULADO");

        LinhaResumo base = linha(r, "Base de cálculo");
        assertThat(base.regular().valor()).isEqualTo("820.00");
        assertThat(base.simples().valor()).isEqualTo("1000.00");
        assertThat(base.diferenca()).isEqualTo("180.00");

        LinhaResumo total = linha(r, "CBS + IBS (débito)");
        assertThat(total.regular().valor()).isEqualTo("72.98");
        assertThat(total.simples().valor()).isEqualTo("11.74");
        assertThat(total.diferenca()).isEqualTo("-61.24");
        assertThat(linha(r, "CBS + IBS líquido").regular().valor()).isEqualTo("72.98");
        assertThat(linha(r, "CBS").regular().campo()).isEqualTo("total.tribCalc.IBSCBSTot.gCBS.vCBS");

        assertThat(r.conclusao().maisBarato()).isEqualTo("SIMPLES");
        assertThat(r.conclusao().diferenca()).isEqualTo("61.24");
        assertThat(r.conclusao().creditosInformados()).isFalse();
        assertThat(r.conclusao().maisCreditoCliente()).isEqualTo("REGULAR");
        assertThat(r.conclusao().diferencaCreditoCliente()).isEqualTo("61.24");

        ComparacaoResponse.ItemComparado item = r.itens().get(0);
        assertThat(item.regular().estado()).isEqualTo("CALCULO_SIMULADO");
        assertThat(item.regular().aliquotaCbs().valor()).isEqualTo("8.80");
        assertThat(item.regular().aliquotaIbs().valor()).isEqualTo("0.10");
        assertThat(item.simples().cbs().valor()).isEqualTo("11.61");
        assertThat(item.simples().memoria()).containsKeys("CBS", "IBS");
        assertThat(item.simples().detalhes().get("Anexo aplicado").valor()).isEqualTo("I");
        assertThat(item.simples().detalhes().get("Regra da alíquota").valor()).isEqualTo("ANEXO_SEM_ISS (PAR_UNICO)");
        assertThat(item.diferenca()).isEqualTo("-61.24");

        assertThat(r.avisos()).anyMatch(a -> a.startsWith("Item 1 (base de cálculo): Campo vPIS"));
        assertThat(r.avisos()).anyMatch(a -> a.contains("x-warning-dados-simulados = 6, CASO_CALCULOS_SIMULADOS"));
        servidor.verify();
    }

    @Test
    void ladoIndisponivelNaoImpedeOOutro() {
        servidor.expect(requestTo(BASE)).andRespond(json("fixtures/base-200.json"));
        servidor.expect(requestTo(REGULAR)).andRespond(request -> {
            throw new IOException("Connection refused");
        });
        servidor.expect(requestTo(SIMPLES)).andRespond(json("fixtures/simples-200.json"));

        ComparacaoResponse r = service.comparar(Dados.requisicao());

        assertThat(r.regular().estado()).isEqualTo("INDISPONIVEL");
        assertThat(r.simples().estado()).isEqualTo("CALCULADO");
        assertThat(linha(r, "CBS + IBS (débito)").regular().valor()).isNull();
        assertThat(linha(r, "CBS + IBS (débito)").simples().valor()).isEqualTo("11.74");
        assertThat(linha(r, "CBS + IBS (débito)").diferenca()).isNull();
        assertThat(linha(r, "Créditos das compras").regular().valor()).isNull();
        assertThat(r.conclusao()).isNull();
        assertThat(r.itens().get(0).regular()).isNull();
    }

    @Test
    void ladoRejeitadoTrazErrosDoProblemJson() {
        servidor.expect(requestTo(BASE)).andRespond(json("fixtures/base-200.json"));
        servidor.expect(requestTo(REGULAR)).andRespond(json("fixtures/regular-200.json"));
        servidor.expect(requestTo(SIMPLES)).andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON).body(Dados.recurso("fixtures/simples-422.json")));

        ComparacaoResponse r = service.comparar(Dados.requisicao());

        assertThat(r.simples().estado()).isEqualTo("REJEITADO");
        assertThat(r.simples().status()).isEqualTo(422);
        assertThat(r.simples().erros()).singleElement()
                .satisfies(e -> assertThat(e.codigo()).isEqualTo("VSN-015"));
        assertThat(linha(r, "CBS + IBS (débito)").regular().valor()).isEqualTo("72.98");
    }

    @Test
    void creditosDasComprasAbatemSoNoRegularEPodemInverterAConclusao() {
        servidor.expect(requestTo(BASE)).andRespond(json("fixtures/base-200.json"));
        servidor.expect(requestTo(REGULAR)).andRespond(json("fixtures/regular-200.json"));
        servidor.expect(requestTo(SIMPLES)).andRespond(json("fixtures/simples-200.json"));

        ComparacaoResponse r = service.comparar(Dados.requisicao(
                new CreditosEntradaRequest(new BigDecimal("62.00"), null)));

        assertThat(linha(r, "Créditos das compras").regular().valor()).isEqualTo("-62.00");
        assertThat(linha(r, "Créditos das compras").simples().valor()).isNull();
        LinhaResumo liquido = linha(r, "CBS + IBS líquido");
        assertThat(liquido.principal()).isTrue();
        assertThat(liquido.regular().valor()).isEqualTo("10.98");
        assertThat(liquido.simples().valor()).isEqualTo("11.74");
        assertThat(liquido.diferenca()).isEqualTo("0.76");

        assertThat(r.conclusao().maisBarato()).isEqualTo("REGULAR");
        assertThat(r.conclusao().diferenca()).isEqualTo("0.76");
        assertThat(r.conclusao().creditosInformados()).isTrue();
        // O crédito gerado ao cliente não depende dos créditos de compra do vendedor.
        assertThat(r.conclusao().maisCreditoCliente()).isEqualTo("REGULAR");
        assertThat(linha(r, "Crédito para o cliente (se ele for do regime regular)").diferenca())
                .isEqualTo("-61.24");
    }

    @Test
    void semConclusaoQuandoUmItemSoFoiCalculadoEmUmRegime() {
        servidor.expect(requestTo(BASE)).andRespond(json("fixtures/base-200.json"));
        servidor.expect(requestTo(REGULAR)).andRespond(json("fixtures/regular-200.json"));
        servidor.expect(requestTo(SIMPLES)).andRespond(withSuccess("""
                {"objetos":[{"nObj":1,"estadoItem":"INCONSISTENCIA_ENTRADA",
                  "erros":[{"code":"VSN-004","title":"Alíquota ausente","detail":"sem alíquota do anexo"}]}]}
                """, MediaType.APPLICATION_JSON));

        ComparacaoResponse r = service.comparar(Dados.requisicao());

        assertThat(r.conclusao()).isNull();
        assertThat(r.avisos().get(0)).startsWith("Os totais não são comparáveis: o(s) item(ns) [1]");
    }

    @Test
    void falhaNaBaseUnificadaNaoChamaAsCalculadoras() {
        servidor.expect(requestTo(BASE)).andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body("{\"title\":\"Natureza inválida\",\"detail\":\"natureza não aceita\"}"));
        servidor.expect(never(), requestTo(REGULAR));
        servidor.expect(never(), requestTo(SIMPLES));

        ComparacaoResponse r = service.comparar(Dados.requisicao());

        assertThat(r.regular().estado()).isEqualTo("NAO_ENVIADO");
        assertThat(r.simples().estado()).isEqualTo("NAO_ENVIADO");
        assertThat(r.itens().get(0).regular().estado()).isEqualTo("SEM_BASE");
        assertThat(r.itens().get(0).regular().erros()).singleElement()
                .satisfies(e -> assertThat(e.titulo()).isEqualTo("Natureza inválida"));
        servidor.verify();
    }

    private static org.springframework.test.web.client.response.DefaultResponseCreator json(String fixture) {
        return withSuccess(Dados.recurso(fixture), MediaType.APPLICATION_JSON);
    }

    private static LinhaResumo linha(ComparacaoResponse r, String rotulo) {
        return r.resumo().stream().filter(l -> l.rotulo().equals(rotulo)).findFirst().orElseThrow();
    }
}
