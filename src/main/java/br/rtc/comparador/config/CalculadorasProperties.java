package br.rtc.comparador.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Endereços e timeouts das calculadoras da Receita (bloco {@code calculadoras} do application.yml).
 * As URLs incluem o context-path {@code /api}.
 */
@ConfigurationProperties("calculadoras")
public record CalculadorasProperties(
        Endpoint regimeRegular,
        Endpoint simplesNacional,
        Duration timeoutConexao,
        Duration timeoutLeitura) {

    public record Endpoint(String url) {
    }
}
