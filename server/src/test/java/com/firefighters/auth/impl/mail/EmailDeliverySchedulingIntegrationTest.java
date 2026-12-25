package com.firefighters.auth.impl.mail;

import com.firefighters.auth.AccountManagement;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:email-scheduling;DB_CLOSE_DELAY=-1",
    "firefighters.registration.delivery.enabled=true", "firefighters.registration.delivery.poll-interval=50ms"
})
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class EmailDeliverySchedulingIntegrationTest {
    @Autowired AccountManagement registrations;
    @MockitoBean JavaMailSender mail;

    @Test
    void committedEmailIsDeliveredByTheConfiguredSchedule() throws Exception {
        var delivered = new CountDownLatch(1);
        doAnswer(call -> { delivered.countDown(); return null; }).when(mail).send(any(SimpleMailMessage.class));
        registrations.register("scheduled_user", "correct horse battery", "scheduled@example.test");
        assertThat(delivered.await(5, TimeUnit.SECONDS)).isTrue();
    }
}
