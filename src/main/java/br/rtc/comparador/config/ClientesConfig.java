package br.rtc.comparador.config;

import java.net.http.HttpClient;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import br.rtc.comparador.cliente.CalculadorasClient;
import br.rtc.comparador.cliente.LeitorJson;

@Configuration
public class ClientesConfig {

    @Bean
    CalculadorasClient calculadorasClient(RestClient.Builder builder, CalculadorasProperties props) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(props.timeoutConexao())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(props.timeoutLeitura());

        RestClient.Builder base = builder.requestFactory(requestFactory);
        RestClient regular = base.clone().baseUrl(props.regimeRegular().url()).build();
        RestClient simples = base.clone().baseUrl(props.simplesNacional().url()).build();
        return new CalculadorasClient(regular, simples, new LeitorJson());
    }

    /** Executor das chamadas paralelas às calculadoras. */
    @Bean(destroyMethod = "close")
    ExecutorService executorCalculadoras() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
