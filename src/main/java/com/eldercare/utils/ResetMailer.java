package com.eldercare.utils;

import com.eldercare.constants.Constants;
import com.eldercare.dto.ResetDelivery;

import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;
import java.util.UUID;

public final class ResetMailer {
    private final String host = env("ELDERCARE_SMTP_HOST");
    private final String outbox = env("ELDERCARE_RESET_OUTBOX");
    public boolean configured() {
        return !host.isBlank() || !outbox.isBlank();
    }

    public void send(ResetDelivery delivery) throws Exception {
        String body = "Bạn đã yêu cầu đặt lại mật khẩu ElderCare.\n\n"
                + "Mã OTP: " + delivery.code() + "\nMã có hiệu lực trong " + Constants.OTP_VALID_MINUTES + " phút."
                + "\n\nNếu bạn không yêu cầu, hãy bỏ qua thư này.";
        if (host.isBlank()) {
            var directory = Path.of(outbox);
            Files.createDirectories(directory);
            Files.writeString(directory.resolve("reset-" + UUID.randomUUID() + ".txt"),
                    "To: " + delivery.email() + "\n\n" + body, StandardOpenOption.CREATE_NEW);
            return;
        }
        String user = env("ELDERCARE_SMTP_USER");
        String port = System.getenv().getOrDefault("ELDERCARE_SMTP_PORT", "587");
        var settings = new Properties();
        settings.setProperty("mail.smtp.host", host);
        settings.setProperty("mail.smtp.port", port);
        settings.setProperty("mail.smtp.auth", Boolean.toString(!user.isBlank()));
        settings.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        settings.setProperty("mail.smtp.connectiontimeout", "5000");
        settings.setProperty("mail.smtp.timeout", "5000");
        settings.setProperty("mail.smtp.writetimeout", "5000");
        if ("465".equals(port)) {
            settings.setProperty("mail.smtp.ssl.enable", "true");
        } else {
            settings.setProperty("mail.smtp.starttls.enable", "true");
            settings.setProperty("mail.smtp.starttls.required", "true");
        }
        var mail = new MimeMessage(Session.getInstance(settings, user.isBlank() ? null : new Authenticator() {
            @Override protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(user, env("ELDERCARE_SMTP_PASSWORD"));
            }
        }));
        mail.setFrom(new InternetAddress(env("ELDERCARE_SMTP_FROM"), true));
        mail.setRecipient(Message.RecipientType.TO, new InternetAddress(delivery.email(), true));
        mail.setSubject("Mã OTP đặt lại mật khẩu ElderCare", StandardCharsets.UTF_8.name());
        mail.setText(body, StandardCharsets.UTF_8.name());
        Transport.send(mail);
    }

    private static String env(String name) {
        return System.getenv().getOrDefault(name, "");
    }
}
