package com.firefighters;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FirefightersApplication {
    public static void main(String[] args) {
        SpringApplication.run(FirefightersApplication.class, args);
    }
}
