package ru.practicum.ewm.auth.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;

import javax.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;

@Service
@Slf4j
public class MailService {
    private final ObjectProvider<JavaMailSender> senderProvider;

    @Value("${spring.mail.host:}")
    private String host;

    @Value("${app.mail.from:}")
    private String from;

    @Value("${app.base-url:http://localhost:3000}")
    private String baseUrl;

    public MailService(ObjectProvider<JavaMailSender> senderProvider) {
        this.senderProvider = senderProvider;
    }

    public void sendPasswordReset(String email, String name, String token, long ttlMinutes) {
        String link = baseUrl + "/#/reset-password?token=" + token;
        if (host == null || host.isBlank()) {
            log.info("SMTP не настроен — письмо для {} не отправлено. Ссылка восстановления: {}", email, link);
            return;
        }
        try {
            String html = StreamUtils.copyToString(
                    new ClassPathResource("mail/reset-password.html").getInputStream(), StandardCharsets.UTF_8);
            html = html.replace("{{name}}", escape(name))
                    .replace("{{link}}", link)
                    .replace("{{ttl}}", String.valueOf(ttlMinutes));

            JavaMailSender sender = senderProvider.getObject();
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(email);
            helper.setSubject("Восстановление пароля — Досуг вместе");
            helper.setText(html, true);
            sender.send(message);
            log.info("Письмо для восстановления пароля отправлено на {}", email);
        } catch (Exception e) {
            log.error("Не удалось отправить письмо на {}: {}", email, e.getMessage());
        }
    }

    private String escape(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
