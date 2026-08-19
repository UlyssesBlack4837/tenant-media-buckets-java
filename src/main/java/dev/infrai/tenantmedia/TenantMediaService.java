package dev.infrai.tenantmedia;

import dev.infrai.tenantmedia.config.InfraiProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(InfraiProperties.class)
public class TenantMediaService {
    public static void main(String[] args) {
        SpringApplication.run(TenantMediaService.class, args);
    }
}
