package br.rtc.comparador;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ComparadorApplication {

    public static void main(String[] args) {
        SpringApplication.run(ComparadorApplication.class, args);
    }
}
