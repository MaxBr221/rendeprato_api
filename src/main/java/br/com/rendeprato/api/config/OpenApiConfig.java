package br.com.rendeprato.api.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI rendePratoOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("RendePrato API")
                        .version("0.1.0")
                        .description("API do RendePrato: otimizacao deterministica de compras saudaveis e cardapios pelo orcamento real."));
    }
}
