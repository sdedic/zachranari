package com.firefighters.auth.impl.mail;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Schedules {@link RegistrationEmailWorker} when delivery is enabled; also enables application scheduling.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class EmailDeliveryConfiguration {
    @Bean
    @ConditionalOnProperty(name = "firefighters.registration.delivery.enabled", havingValue = "true", matchIfMissing = true)
    DeliverySchedule registrationEmailSchedule(RegistrationEmailWorker worker) {
        return new DeliverySchedule(worker);
    }

    static class DeliverySchedule {
        private final RegistrationEmailWorker worker;

        DeliverySchedule(RegistrationEmailWorker worker) { this.worker = worker; }

        @Scheduled(fixedDelayString = "${firefighters.registration.delivery.poll-interval}",
            initialDelayString = "${firefighters.registration.delivery.poll-interval}")
        public void deliver() { worker.deliverPending(); }
    }
}
