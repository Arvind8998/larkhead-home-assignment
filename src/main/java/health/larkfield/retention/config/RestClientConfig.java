package health.larkfield.retention.config;

import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    /**
     * A dedicated client for the contact-policy service. Timeouts are short and explicit:
     * the service is owned by another team, and a slow dependency must not stall a run of
     * several thousand members.
     */
    @Bean
    public RestClient contactPolicyRestClient(LarkfieldProperties properties,
                                              RestClient.Builder builder) {
        LarkfieldProperties.Policy policy = properties.getPolicy();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) policy.getConnectTimeout().toMillis());
        factory.setReadTimeout((int) policy.getReadTimeout().toMillis());
        return builder
                .baseUrl(policy.getBaseUrl())
                .requestFactory(factory)
                .build();
    }

    /** Keeps the default auto-configured builder usable elsewhere without our timeouts. */
    @Bean
    public RestClientCustomizer defaultRestClientCustomizer() {
        return builder -> { };
    }
}
