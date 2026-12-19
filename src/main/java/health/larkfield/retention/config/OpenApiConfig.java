package health.larkfield.retention.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI larkfieldOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Larkfield retention API")
                .version("1.0.0")
                .description("Coach morning list and policy-checked automated outreach."));
    }
}
