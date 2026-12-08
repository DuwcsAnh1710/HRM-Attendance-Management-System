package com.example.hrms.features.notification;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Slf4j
public class EmailDelivery {
    public record Message(String recipient, String subject, String text) {
        @Override
        public String toString() {
            return "Email delivery request";
        }
    }

    private final JavaMailSender sender;
    private final boolean enabled;
    private final String from;

    public EmailDelivery(JavaMailSender sender, @Value("${app.mail.enabled}") boolean enabled,
                         @Value("${app.mail.from}") String from) {
        this.sender = sender;
        this.enabled = enabled;
        this.from = from;
    }

    @Async("hrmsMailExecutor")
    @TransactionalEventListener
    public void sendAfterCommit(Message event) {
        if (!enabled) {
            log.info("Email delivery skipped in log-only mode");
            return;
        }
        try {
            var message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(event.recipient());
            message.setSubject(event.subject());
            message.setText(event.text());
            sender.send(message);
        } catch (Exception error) {
            // Provider errors may contain addresses or message content.
            log.warn("SMTP delivery failed ({})", error.getClass().getSimpleName());
        }
    }
}
