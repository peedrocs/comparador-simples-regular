package br.rtc.comparador.servico;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import br.rtc.comparador.cliente.CalculadorasClient;
import br.rtc.comparador.cliente.RespostaApi;
import tools.jackson.databind.JsonNode;

/**
 * Catálogo de atividades do Simples (cAtivSN) vigente na data, para o select do formulário.
 */
@Service
public class AtividadesService {

    /**
     * @param anexo          rótulo do anexo para exibição (ex.: "I, menos ICMS")
     * @param anexoSemFatorR anexo (I..V) usado com fator r inferior a 28%, ou quando o fator r não se aplica
     * @param anexoComFatorR anexo (I..V) usado com fator r igual ou superior a 28%; {@code null} se não se aplica
     */
    public record Atividade(String codigo, String descricao, String anexo, String anexoSemFatorR,
            String anexoComFatorR, boolean sujeitaFatorR) {
    }

    public static class CalculadoraIndisponivelException extends RuntimeException {
        public CalculadoraIndisponivelException(String mensagem) {
            super(mensagem);
        }
    }

    private final CalculadorasClient client;

    public AtividadesService(CalculadorasClient client) {
        this.client = client;
    }

    /**
     * Atividades disponíveis e admissíveis no tipo de documento. Atividade sem tipos de documento
     * vinculados é admissível em qualquer tpDoc suportado.
     */
    public List<Atividade> listar(LocalDate data, String tpDoc) {
        RespostaApi resposta = client.atividades(data);
        if (!resposta.sucesso() || !resposta.corpo().isArray()) {
            String detalhe = resposta.falha() != null ? resposta.falha() : "HTTP " + resposta.status();
            throw new CalculadoraIndisponivelException(
                    "Não foi possível consultar as atividades na calculadora do Simples: " + detalhe);
        }

        List<Atividade> atividades = new ArrayList<>();
        for (JsonNode a : resposta.corpo()) {
            if (a.path("disponivel").isBoolean() && !a.path("disponivel").asBoolean()) {
                continue;
            }
            JsonNode docs = a.path("tpDocsAdmissiveis");
            boolean admissivel = !docs.isArray() || docs.isEmpty() || contem(docs, tpDoc);
            if (tpDoc == null || admissivel) {
                atividades.add(new Atividade(a.path("codigo").asString(), a.path("descricao").asString(),
                        a.path("rotuloAnexo").asString(), textoOuNulo(a, "anexoSemFatorR"),
                        textoOuNulo(a, "anexoComFatorR"), a.path("sujeitaFatorR").asBoolean(false)));
            }
        }
        return atividades;
    }

    private static String textoOuNulo(JsonNode no, String campo) {
        JsonNode v = no.get(campo);
        return v == null || v.isNull() ? null : v.asString();
    }

    private static boolean contem(JsonNode docs, String tpDoc) {
        for (JsonNode d : docs) {
            if (d.asString().equals(tpDoc)) {
                return true;
            }
        }
        return false;
    }
}
