package br.rtc.comparador.cliente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import br.rtc.comparador.Dados;
import br.rtc.comparador.dto.entrada.ComparacaoRequest;
import br.rtc.comparador.servico.MapeadorPayloads;

class CalculadorasClientTest {

    private MockRestServiceServer servidor;
    private CalculadorasClient client;
    private final ComparacaoRequest req = Dados.requisicao();

    @BeforeEach
    void configurar() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        client = new CalculadorasClient(
                builder.clone().baseUrl("http://regular/api").build(),
                builder.clone().baseUrl("http://simples/api").build(),
                new LeitorJson());
    }

    @Test
    void baseUnificadaPreservaDecimaisComoBigDecimal() {
        servidor.expect(requestTo("http://regular/api/calculadora/base-calculo/base-calculo-unificada"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(Dados.recurso("fixtures/base-200.json"), MediaType.APPLICATION_JSON));

        RespostaApi resposta = client.baseUnificada(MapeadorPayloads.baseUnificada(req, req.itens().get(0)));

        assertThat(resposta.sucesso()).isTrue();
        assertThat(LeitorJson.decimal(resposta.corpo(), "/baseRG")).isEqualTo(new BigDecimal("820.00000000"));
        servidor.verify();
    }

    @Test
    void regularGuardaCabecalhoDeDadosSimulados() {
        servidor.expect(requestTo("http://regular/api/calculadora/observabilidade/regime-geral"))
                .andRespond(withSuccess(Dados.recurso("fixtures/regular-200.json"), MediaType.APPLICATION_JSON)
                        .header("x-warning-dados-simulados", "6"));

        RespostaApi resposta = client.regimeRegular(MapeadorPayloads.regimeRegular("id", req, java.util.List.of()));

        assertThat(resposta.sucesso()).isTrue();
        assertThat(resposta.avisoDadosSimulados()).isEqualTo("6");
    }

    @Test
    void erro422DevolveCorpoProblemSemLancarExcecao() {
        servidor.expect(requestTo("http://simples/api/calculadora/observabilidade/simples-nacional/nao-assistido"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body(Dados.recurso("fixtures/simples-422.json")));

        RespostaApi resposta = client.simplesNacional(MapeadorPayloads.simplesNacional("id", req, java.util.List.of()));

        assertThat(resposta.sucesso()).isFalse();
        assertThat(resposta.status()).isEqualTo(422);
        assertThat(LeitorJson.texto(resposta.corpo(), "/errors/0/code")).isEqualTo("VSN-015");
    }

    @Test
    void falhaDeConexaoViraIndisponivel() {
        servidor.expect(requestTo("http://simples/api/calculadora/simples-nacional/atividades?data=2027-03-15"))
                .andRespond(request -> {
                    throw new IOException("Connection refused");
                });

        RespostaApi resposta = client.atividades(LocalDate.of(2027, 3, 15));

        assertThat(resposta.sucesso()).isFalse();
        assertThat(resposta.falha()).contains("Connection refused");
    }
}
