package dev.alencar.weir;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootApplication
public class WeirApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(WeirApplication.class, args);
    }
}
