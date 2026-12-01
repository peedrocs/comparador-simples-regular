package br.rtc.comparador.cliente;

import tools.jackson.databind.JsonNode;

/**
 * Resposta bruta de uma chamada a uma calculadora.
 *
 * @param status              status HTTP, ou {@code null} se não houve resposta
 * @param corpo               corpo JSON, ou {@code null} se vazio ou não-JSON
 * @param avisoDadosSimulados cabeçalho {@code x-warning-dados-simulados} (só regime regular)
 * @param falha               descrição da falha de comunicação, ou {@code null} se houve resposta
 */
public record RespostaApi(Integer status, JsonNode corpo, String avisoDadosSimulados, String falha) {

    public static RespostaApi indisponivel(String falha) {
        return new RespostaApi(null, null, null, falha);
    }

    public boolean sucesso() {
        return falha == null && status != null && status >= 200 && status < 300 && corpo != null;
    }
}
