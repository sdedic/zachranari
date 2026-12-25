package com.firefighters;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Bootstraps the REST server and configuration-property discovery for the application.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class FirefightersApplication {
    /**
     * Starts the backend with Spring Boot's normal configuration processing.
     * @param args command-line application options
     */
    public static void main(String[] args) {
        SpringApplication.run(FirefightersApplication.class, args);
    }
}
