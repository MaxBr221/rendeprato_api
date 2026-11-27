package br.com.rendeprato.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class RendePratoApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(RendePratoApiApplication.class, args);
    }
}
