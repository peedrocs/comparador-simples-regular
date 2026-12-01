package br.rtc.comparador.cliente;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.time.LocalDate;

import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import br.rtc.comparador.integracao.BaseUnificadaPayload;
import br.rtc.comparador.integracao.RegularOperacaoPayload;
import br.rtc.comparador.integracao.SimplesOperacaoPayload;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

/**
 * Cliente HTTP das duas calculadoras da Receita. Nunca lança exceção por status HTTP:
 * devolve sempre uma {@link RespostaApi}, para que cada lado da comparação trate o próprio erro.
 */
public class CalculadorasClient {

    static final String BASE_UNIFICADA = "/calculadora/base-calculo/base-calculo-unificada";
    static final String REGIME_GERAL = "/calculadora/observabilidade/regime-geral";
    static final String SIMPLES_NACIONAL = "/calculadora/observabilidade/simples-nacional/nao-assistido";
    static final String ATIVIDADES = "/calculadora/simples-nacional/atividades";
    static final String CABECALHO_DADOS_SIMULADOS = "x-warning-dados-simulados";

    private final RestClient regular;
    private final RestClient simples;
    private final LeitorJson leitor;

    public CalculadorasClient(RestClient regular, RestClient simples, LeitorJson leitor) {
        this.regular = regular;
        this.simples = simples;
        this.leitor = leitor;
    }

    public RespostaApi baseUnificada(BaseUnificadaPayload payload) {
        return post(regular, BASE_UNIFICADA, payload);
    }

    public RespostaApi regimeRegular(RegularOperacaoPayload payload) {
        return post(regular, REGIME_GERAL, payload);
    }

    public RespostaApi simplesNacional(SimplesOperacaoPayload payload) {
        return post(simples, SIMPLES_NACIONAL, payload);
    }

    public RespostaApi atividades(LocalDate data) {
        try {
            return simples.get()
                    .uri(uri -> uri.path(ATIVIDADES).queryParam("data", data).build())
                    .accept(MediaType.APPLICATION_JSON)
                    .exchange((request, response) -> ler(response.getStatusCode().value(),
                            response.getBody().readAllBytes(), null));
        } catch (ResourceAccessException e) {
            return RespostaApi.indisponivel(e.getMessage());
        }
    }

    private RespostaApi post(RestClient cliente, String caminho, Object payload) {
        try {
            return cliente.post()
                    .uri(caminho)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON)
                    .body(payload)
                    .exchange((request, response) -> ler(response.getStatusCode().value(),
                            response.getBody().readAllBytes(),
                            response.getHeaders().getFirst(CABECALHO_DADOS_SIMULADOS)));
        } catch (ResourceAccessException e) {
            return RespostaApi.indisponivel(e.getMessage());
        }
    }

    private RespostaApi ler(int status, byte[] bytes, String avisoDadosSimulados) {
        String texto = new String(bytes, UTF_8);
        JsonNode corpo = null;
        if (!texto.isBlank()) {
            try {
                corpo = leitor.ler(texto);
            } catch (JacksonException e) {
                corpo = null;
            }
        }
        return new RespostaApi(status, corpo, avisoDadosSimulados, null);
    }
}
