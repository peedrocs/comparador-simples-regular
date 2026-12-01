package br.rtc.comparador.cliente;

import java.math.BigDecimal;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lê as respostas das calculadoras como árvore JSON, preservando números decimais
 * como {@link BigDecimal} (nunca {@code double}).
 */
public class LeitorJson {

    private final JsonMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();

    public JsonNode ler(String json) {
        return mapper.readTree(json);
    }

    /**
     * Valor decimal no caminho (JSON Pointer) ou {@code null} se ausente. As calculadoras
     * devolvem valores ora como string ({@code "42.24"}), ora como número.
     */
    public static BigDecimal decimal(JsonNode raiz, String ponteiro) {
        if (raiz == null) {
            return null;
        }
        JsonNode no = raiz.at(ponteiro);
        if (no.isMissingNode() || no.isNull()) {
            return null;
        }
        if (no.isNumber()) {
            return no.decimalValue();
        }
        String texto = no.asString().trim();
        return texto.isEmpty() ? null : new BigDecimal(texto);
    }

    /** Texto no caminho (JSON Pointer) ou {@code null} se ausente. */
    public static String texto(JsonNode raiz, String ponteiro) {
        if (raiz == null) {
            return null;
        }
        JsonNode no = raiz.at(ponteiro);
        return no.isMissingNode() || no.isNull() ? null : no.asString();
    }
}
