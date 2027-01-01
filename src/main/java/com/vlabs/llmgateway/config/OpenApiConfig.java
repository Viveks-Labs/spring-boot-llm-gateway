package com.vlabs.llmgateway.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.info.License;
import org.springframework.context.annotation.Configuration;

/** The title and introduction shown at the top of Swagger UI. */
@Configuration
@OpenAPIDefinition(info = @Info(
        title = "LLM Gateway",
        version = "v1",
        description = "One API in front of many AI models. Asks the first model in provider-order, and moves on to the "
                + "next one if it can't answer. Includes response caching and cost tracking.",
        contact = @Contact(name = "Vivek's Labs", url = "https://vivek.id"),
        license = @License(name = "Apache License 2.0", url = "https://www.apache.org/licenses/LICENSE-2.0")))
public class OpenApiConfig {
}
