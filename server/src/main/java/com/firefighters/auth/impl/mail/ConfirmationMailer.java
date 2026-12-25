package com.firefighters.auth.impl.mail;

import java.time.Instant;

import com.firefighters.auth.impl.RegistrationProperties;
import com.firefighters.dao.auth.TokenPurpose;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class ConfirmationMailer {
    private final JavaMailSender mail;
    private final RegistrationProperties settings;

    public ConfirmationMailer(JavaMailSender mail, RegistrationProperties settings) {
        this.mail = mail;
        this.settings = settings;
    }

    public void send(String email, String username, String token, Instant expiresAt) {
        send(email, username, token, expiresAt, TokenPurpose.EMAIL_VERIFICATION);
    }

    public void send(String email, String username, String token, Instant expiresAt, TokenPurpose purpose) {
        var message = new SimpleMailMessage();
        message.setFrom(settings.from());
        message.setTo(email);
        message.setSubject(purpose == TokenPurpose.EMAIL_VERIFICATION ? "Confirm your Firefighters account" : "Reset your Firefighters password");
        message.setText("Hello " + username + ",\n\nYour " + (purpose == TokenPurpose.EMAIL_VERIFICATION ? "confirmation" : "password recovery") + " code is:\n\n" + token
            + (purpose == TokenPurpose.EMAIL_VERIFICATION
                ? "\n\nEnter this code in Firefighters to confirm your email."
                : "\n\nEnter this code in Firefighters to choose a new password. Your password has not been changed.")
            + " It expires at " + expiresAt + " (UTC)."
            + "\n\nIf you did not request this email, you can ignore this message.\n");
        mail.send(message);
    }
}
