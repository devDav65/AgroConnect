package tg.agriconnect;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.modulith.Modulithic;

@SpringBootApplication
@ConfigurationPropertiesScan
@Modulithic(sharedModules = "common")
public class AgriConnectApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgriConnectApplication.class, args);
    }
}
