package ec.biu.cse6052.saas.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("SaaS de Facturación Electrónica SRI - CSE6052")
                        .version("1.0.0")
                        .description("""
                                API REST que recibe la factura en JSON desde el ERP del cliente, la valida, la transforma a XML \
                                (esquema SRI factura v2.1.0), la valida contra el XSD, la firma con XAdES-BES, la envía al \
                                ambiente de PRUEBAS del SRI, consulta su autorización y genera el RIDE en PDF.

                                1. Ejecute POST /api/v1/auth/login con las credenciales del cliente.
                                2. Pulse **Authorize** y pegue el token (sin la palabra Bearer).
                                3. Use los endpoints de facturas.""")
                        .contact(new Contact().name("Ing. Darwin Campoverde - BIU MSc Computer Software Engineering")))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
