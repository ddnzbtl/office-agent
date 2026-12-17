package com.example.officeagent.service;

import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.domain.MailAttachment;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 真实 SMTP 发送（默认 QQ 邮箱）；支持多附件。
 */
@Service
@ConditionalOnProperty(prefix = "office-agent.mail", name = "mock-enabled", havingValue = "false")
@ConditionalOnBean(JavaMailSender.class)
public class SmtpMailService {

    private static final Logger log = LoggerFactory.getLogger(SmtpMailService.class);

    private final JavaMailSender mailSender;
    private final OfficeAgentProperties properties;

    public SmtpMailService(JavaMailSender mailSender, OfficeAgentProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    public void send(String to, String subject, String body) throws Exception {
        send(to, subject, body, List.of());
    }

    public void send(String to, String subject, String body, List<MailAttachment> attachments) throws Exception {
        try {
            boolean multipart = !CollectionUtils.isEmpty(attachments);
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, multipart, "UTF-8");
            String from = resolveFrom();
            helper.setFrom(new InternetAddress(from, "智能办公Agent", "UTF-8"));
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(body == null ? "" : body, false);
            if (multipart) {
                for (MailAttachment att : attachments) {
                    if (att == null || att.getContent() == null || att.getContent().length == 0) {
                        continue;
                    }
                    String name = StringUtils.hasText(att.getFileName()) ? att.getFileName() : "attachment.bin";
                    helper.addAttachment(name, new ByteArrayResource(att.getContent()) {
                        @Override
                        public String getFilename() {
                            return name;
                        }
                    }, att.getContentType());
                }
            }
            mailSender.send(message);
            log.info("SMTP 邮件已发送 to={}, subject={}, attachments={}",
                    to, subject, multipart ? attachments.size() : 0);
        } catch (MailAuthenticationException | AuthenticationFailedException e) {
            throw new IllegalStateException(
                    "QQ 邮箱 SMTP 认证失败：请确认使用的是「授权码」而非登录密码，"
                            + "并在 QQ 邮箱设置中已开启 SMTP 服务。详情：" + rootMessage(e), e);
        } catch (MessagingException e) {
            throw new IllegalStateException("SMTP 发送失败：" + rootMessage(e), e);
        }
    }

    private String resolveFrom() {
        String from = properties.getMail().getFrom();
        if (!StringUtils.hasText(from)) {
            from = properties.getMail().getUsername();
        }
        if (!StringUtils.hasText(from)) {
            throw new IllegalStateException("未配置发件人：office-agent.mail.from 或 username");
        }
        return from.trim();
    }

    private static String rootMessage(Throwable e) {
        Throwable cur = e;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        String msg = cur.getMessage();
        return msg == null || msg.isBlank() ? e.getClass().getSimpleName() : msg;
    }
}
