package com.example.officeagent.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.util.StringUtils;

import java.util.Properties;

/**
 * 基于 office-agent.mail.* 构建 JavaMailSender（默认按 QQ 邮箱 SMTP 配置）。
 * 需同时：mock-enabled=false，且 username/password（授权码）非空。
 */
@Configuration
@ConditionalOnProperty(prefix = "office-agent.mail", name = "mock-enabled", havingValue = "false")
public class SmtpMailConfiguration {

    private static final Logger log = LoggerFactory.getLogger(SmtpMailConfiguration.class);

    @Bean
    ApplicationRunner mailCredentialReminder(OfficeAgentProperties properties,
                                             org.springframework.beans.factory.ObjectProvider<JavaMailSender> mailSender) {
        return args -> {
            if (properties.getMail().isMockEnabled()) {
                return;
            }
            if (mailSender.getIfAvailable() == null) {
                log.warn("真实邮件已开启，但未检测到 SMTP 凭证。请设置 QQ_MAIL_USER / QQ_MAIL_AUTH_CODE，"
                        + "或配置 application-local.properties；否则 sendEmail 无法真实投递。");
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean(JavaMailSender.class)
    @ConditionalOnExpression("T(org.springframework.util.StringUtils).hasText('${office-agent.mail.username:}') "
            + "&& T(org.springframework.util.StringUtils).hasText('${office-agent.mail.password:}')")
    public JavaMailSender javaMailSender(OfficeAgentProperties properties) {
        OfficeAgentProperties.Mail mail = properties.getMail();

        String host = StringUtils.hasText(mail.getHost()) ? mail.getHost() : "smtp.qq.com";
        int port = mail.getPort() > 0 ? mail.getPort() : 465;

        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(host);
        sender.setPort(port);
        sender.setUsername(mail.getUsername().trim());
        sender.setPassword(mail.getPassword().trim());
        sender.setDefaultEncoding("UTF-8");

        Properties props = sender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.timeout", "15000");
        props.put("mail.smtp.connectiontimeout", "15000");
        props.put("mail.smtp.writetimeout", "15000");

        // QQ 推荐 465 + SSL；587 则走 STARTTLS
        if (port == 465 || mail.isSsl()) {
            props.put("mail.smtp.ssl.enable", "true");
            props.put("mail.smtp.ssl.trust", host);
            props.put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory");
            props.put("mail.smtp.socketFactory.port", String.valueOf(port));
            props.put("mail.smtp.socketFactory.fallback", "false");
        } else if (mail.isTls()) {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
        }

        log.info("已启用真实 SMTP：host={}, port={}, user={}", host, port, mail.getUsername());
        return sender;
    }
}
