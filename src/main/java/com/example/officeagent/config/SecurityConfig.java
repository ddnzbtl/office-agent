package com.example.officeagent.config;

import com.example.officeagent.config.OfficeAgentProperties.Security;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HeaderWriterLogoutHandler;
import org.springframework.security.web.header.writers.ClearSiteDataHeaderWriter;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;

@Configuration
@ConditionalOnProperty(prefix = "office-agent.security", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/css/**", "/js/**", "/h2-console/**", "/login", "/error",
                                "/actuator/health", "/actuator/info", "/actuator/prometheus").permitAll()
                        .requestMatchers("/api/admin/**", "/admin", "/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .defaultSuccessUrl("/", true)
                        .failureUrl("/login?error")
                        .permitAll())
                .logout(logout -> logout
                        // CSRF 已关闭：同时支持侧栏链接 GET 与表单 POST
                        .logoutRequestMatcher(new OrRequestMatcher(
                                new AntPathRequestMatcher("/logout", "GET"),
                                new AntPathRequestMatcher("/logout", "POST")))
                        .logoutSuccessUrl("/login?logout")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID")
                        .addLogoutHandler(new HeaderWriterLogoutHandler(
                                new ClearSiteDataHeaderWriter(ClearSiteDataHeaderWriter.Directive.COOKIES)))
                        .permitAll())
                .headers(h -> h.frameOptions(f -> f.sameOrigin()));
        return http.build();
    }

    /**
     * 登录账号与组织工号绑定（见 CurrentUserService）：
     * admin→E0002 ADMIN；demo→E0001 EMPLOYEE；
     * liming→E1002 MANAGER；wangfang→E1003 SALES；zhang→E1001 DIRECTOR。
     */
    @Bean
    UserDetailsService userDetailsService(OfficeAgentProperties properties) {
        Security sec = properties.getSecurity();
        PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        java.util.List<org.springframework.security.core.userdetails.UserDetails> users = new java.util.ArrayList<>();
        users.add(User.withUsername(sec.getAdminUsername())
                .password(encoder.encode(sec.getAdminPassword()))
                .roles("ADMIN", "USER")
                .build());
        users.add(User.withUsername(sec.getUserUsername())
                .password(encoder.encode(sec.getUserPassword()))
                .roles("USER")
                .build());
        // 可选多角色演示账号：仅在显式配置环境变量密码时启用，避免硬编码弱口令
        addOptionalUser(users, encoder, "liming", System.getenv("OFFICE_LIMING_PASSWORD"), "USER");
        addOptionalUser(users, encoder, "wangfang", System.getenv("OFFICE_WANGFANG_PASSWORD"), "USER");
        addOptionalUser(users, encoder, "zhang", System.getenv("OFFICE_ZHANG_PASSWORD"), "USER");
        return new InMemoryUserDetailsManager(users);
    }

    private static void addOptionalUser(java.util.List<org.springframework.security.core.userdetails.UserDetails> users,
                                        PasswordEncoder encoder, String username, String rawPassword, String... roles) {
        if (rawPassword != null && !rawPassword.isBlank()) {
            users.add(User.withUsername(username)
                    .password(encoder.encode(rawPassword))
                    .roles(roles)
                    .build());
        }
    }
}
