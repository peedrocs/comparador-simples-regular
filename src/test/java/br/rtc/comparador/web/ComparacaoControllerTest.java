package br.rtc.comparador.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import br.rtc.comparador.Dados;
import br.rtc.comparador.cliente.CalculadorasClient;
import br.rtc.comparador.cliente.LeitorJson;
import br.rtc.comparador.cliente.RespostaApi;
import br.rtc.comparador.integracao.BaseUnificadaPayload;
import br.rtc.comparador.integracao.SimplesOperacaoPayload;

@SpringBootTest
@AutoConfigureMockMvc
class ComparacaoControllerTest {

    /** Corpo como o frontend envia: números como texto, campos opcionais nulos. */
    private static final String CORPO = """
            {
              "data": "2027-03-15", "tpDoc": "55", "crt": "1", "uf": "RS", "municipio": "4314902",
              "aliquotasNominais": { "cbs": "8.8", "ibsUf": "0.05", "ibsMun": "0.05" },
              "aliquotasSimples": { "fatorR": null, "anexoI": { "pCBSSN": "1.1612", "pIBSSN": "0.0129" } },
              "creditosEntrada": { "cbs": "62.00", "ibs": null },
              "itens": [ {
                "ncm": "10063021", "nbs": null, "cClassTrib": "000001", "cst": "000", "cAtivSN": "01",
                "componentes": { "vProd": "1000.00", "vICMS": "180.00" }
              } ]
            }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CalculadorasClient client;

    private final LeitorJson leitor = new LeitorJson();

    @Test
    void comparaComOsNomesDeCampoDoFrontend() throws Exception {
        when(client.baseUnificada(any())).thenReturn(ok("fixtures/base-200.json"));
        when(client.regimeRegular(any())).thenReturn(ok("fixtures/regular-200.json"));
        when(client.simplesNacional(any())).thenReturn(ok("fixtures/simples-200.json"));

        mvc.perform(post("/api/comparacoes").contentType(MediaType.APPLICATION_JSON).content(CORPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conclusao.maisBarato").value("REGULAR"))
                .andExpect(jsonPath("$.conclusao.diferenca").value("0.76"))
                .andExpect(jsonPath("$.conclusao.creditosInformados").value(true))
                .andExpect(jsonPath("$.itens[0].cClassTrib").value("000001"));

        ArgumentCaptor<BaseUnificadaPayload> base = ArgumentCaptor.forClass(BaseUnificadaPayload.class);
        verify(client).baseUnificada(base.capture());
        assertThat(base.getValue().vProd()).isEqualTo(new BigDecimal("1000.00"));
        assertThat(base.getValue().vICMS()).isEqualTo(new BigDecimal("180.00"));
        assertThat(base.getValue().natureza()).isEqualTo("bem");

        ArgumentCaptor<SimplesOperacaoPayload> simples = ArgumentCaptor.forClass(SimplesOperacaoPayload.class);
        verify(client).simplesNacional(simples.capture());
        SimplesOperacaoPayload.Item item = simples.getValue().itens().get(0);
        assertThat(item.cClassTrib()).isEqualTo("000001");
        assertThat(item.cAtivSN()).isEqualTo("01");
        assertThat(item.baseCalculo()).isEqualTo("1000.00");
        SimplesOperacaoPayload.AliquotasEfetivas aliquotas = simples.getValue().aliquotasEfetivas();
        assertThat(aliquotas.anexoI().pCBSSN()).isEqualTo("1.1612");
        assertThat(aliquotas.impedimentoSublimite()).isFalse();
        assertThat(aliquotas.anexoII()).isNull();
    }

    @Test
    void validaDataMinimaENcmOuNbs() throws Exception {
        String invalido = CORPO.replace("2027-03-15", "2026-06-15").replace("\"nbs\": null", "\"nbs\": \"114051000\"")
                .replace("\"pIBSSN\": \"0.0129\"", "\"pIBSSN\": null");

        mvc.perform(post("/api/comparacoes").contentType(MediaType.APPLICATION_JSON).content(invalido))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Dados inválidos"))
                .andExpect(jsonPath("$.erros[?(@.campo == 'dataSuportada')]").exists())
                .andExpect(jsonPath("$.erros[?(@.campo == 'itens[0].ncmOuNbs')]").exists())
                .andExpect(jsonPath("$.erros[?(@.campo == 'ibsSimplesInformado')]").exists());
    }

    @Test
    void atividadesFiltraPorTipoDeDocumento() throws Exception {
        String catalogo = """
                [ {"codigo":"01","descricao":"Revenda","rotuloAnexo":"I","anexoSemFatorR":"I","anexoComFatorR":null,
                   "sujeitaFatorR":false,"disponivel":true,"tpDocsAdmissiveis":["55","65"]},
                  {"codigo":"12","descricao":"Serviço","rotuloAnexo":"III","disponivel":true,"tpDocsAdmissiveis":["91"]},
                  {"codigo":"20","descricao":"Sem vínculo","rotuloAnexo":"I","disponivel":true,"tpDocsAdmissiveis":[]},
                  {"codigo":"30","descricao":"Indisponível","rotuloAnexo":"V","disponivel":false,"tpDocsAdmissiveis":[]} ]
                """;
        when(client.atividades(any())).thenReturn(new RespostaApi(200, leitor.ler(catalogo), null, null));

        mvc.perform(get("/api/atividades").param("data", "2027-03-15").param("tpDoc", "55"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].codigo").value("01"))
                .andExpect(jsonPath("$[0].anexoSemFatorR").value("I"))
                .andExpect(jsonPath("$[1].codigo").value("20"));
    }

    @Test
    void atividadesComSimplesForaDoArDevolve502() throws Exception {
        when(client.atividades(any())).thenReturn(RespostaApi.indisponivel("Connection refused"));

        mvc.perform(get("/api/atividades").param("data", "2027-03-15"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.title").value("Calculadora indisponível"));
    }

    private RespostaApi ok(String fixture) {
        return new RespostaApi(200, leitor.ler(Dados.recurso(fixture)), null, null);
    }
}
