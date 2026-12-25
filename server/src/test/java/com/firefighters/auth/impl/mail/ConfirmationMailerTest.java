package com.firefighters.auth.impl.mail;

import com.firefighters.auth.impl.mail.ConfirmationMailer;
import com.firefighters.auth.impl.RegistrationProperties;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.assertj.core.api.Assertions.assertThat;

class ConfirmationMailerTest {
    @Test
    void sendsAConfirmationThroughTheConfiguredSmtpTransport() throws Exception {
        try (var smtp = new ServerSocket(0); var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            smtp.setSoTimeout(5000);
            var received = executor.submit(() -> {
                try (var socket = smtp.accept();
                     var input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                     var output = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8)) {
                    socket.setSoTimeout(5000);
                    output.println("220 localhost ESMTP");
                    var message = new StringBuilder();
                    for (String line; (line = input.readLine()) != null;) {
                        if (line.equals("DATA")) {
                            output.println("354 Send message");
                            while (!(line = input.readLine()).equals(".")) message.append(line).append("\r\n");
                            output.println("250 Accepted");
                        } else if (line.equals("QUIT")) {
                            output.println("221 Bye");
                            break;
                        } else {
                            output.println("250 OK");
                        }
                    }
                    return message.toString();
                }
            });
            var sender = new JavaMailSenderImpl();
            sender.setHost("127.0.0.1");
            sender.setPort(smtp.getLocalPort());
            sender.getJavaMailProperties().setProperty("mail.smtp.connectiontimeout", "5000");
            sender.getJavaMailProperties().setProperty("mail.smtp.timeout", "5000");
            var settings = new RegistrationProperties("registration@example.test", Duration.ofSeconds(60), Duration.ofMinutes(15), 5);
            new ConfirmationMailer(sender, settings).send("player@example.test", "player", "ABCD234567", java.time.Instant.parse("2026-12-02T18:00:00Z"));
            var message = new MimeMessage(Session.getInstance(new Properties()),
                new ByteArrayInputStream(received.get(10, TimeUnit.SECONDS).getBytes(StandardCharsets.UTF_8)));
            assertThat(message.getAllRecipients()[0].toString()).isEqualTo("player@example.test");
            assertThat(message.getFrom()[0].toString()).isEqualTo("registration@example.test");
            assertThat(message.getSubject()).isEqualTo("Confirm your Firefighters account");
            assertThat(message.getContent().toString()).contains("ABCD234567", "2026-12-02T18:00:00Z");
        }
    }
}
