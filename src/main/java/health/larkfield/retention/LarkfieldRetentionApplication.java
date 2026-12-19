package health.larkfield.retention;

import health.larkfield.retention.config.LarkfieldProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(LarkfieldProperties.class)
public class LarkfieldRetentionApplication {

    public static void main(String[] args) {
        SpringApplication.run(LarkfieldRetentionApplication.class, args);
    }
}
