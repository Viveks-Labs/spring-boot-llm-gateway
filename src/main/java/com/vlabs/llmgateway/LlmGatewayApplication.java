package com.vlabs.llmgateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Starts the gateway. Run this class from Eclipse with <b>Run As &gt; Java Application</b>.
 *
 * <p>When it is running:
 * <ul>
 * <li>http://127.0.0.1:8080 is the chat page</li>
 * <li>http://127.0.0.1:8080/swagger-ui.html is Swagger, for trying every API</li>
 * </ul>
 *
 * <p>How one question travels through the code:
 * <pre>
 * GatewayController   receives POST /v1/chat
 * ChatService         looks for a saved answer in ResponseCache
 * ProviderRouter      if there is none, asks each provider in turn until one answers
 * CostCalculator      works out the cost
 * UsageService        saves the tokens and cost in the database
 * </pre>
 *
 * <p>{@code @ConfigurationPropertiesScan} makes Spring load {@code GatewayProperties} from application.yml.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class LlmGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(LlmGatewayApplication.class, args);
    }
}
