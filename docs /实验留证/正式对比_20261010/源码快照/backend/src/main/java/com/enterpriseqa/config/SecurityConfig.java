package com.enterpriseqa.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Map;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final ObjectMapper objectMapper;

    public SecurityConfig(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/health", "/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers("/api/auth/me", "/api/auth/logout").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/knowledge-bases/accessible").hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers("/api/knowledge-bases/**").hasRole("ADMIN")
                        // 管理员：资料上传、索引、片段与检索调试
                        .requestMatchers(HttpMethod.POST, "/api/documents/upload").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/documents/*/index-range").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/documents/*/index").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/documents/*/publish").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/documents/*/unpublish").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/documents/*/chunks").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/documents/search").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/documents/*/pages/*").hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers(HttpMethod.GET, "/api/documents/*").hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers(HttpMethod.GET, "/api/documents").hasAnyRole("ADMIN", "EMPLOYEE")
                        // 员工与管理员均可问答
                        .requestMatchers(HttpMethod.POST, "/api/documents/*/ask", "/api/documents/*/ask/stream")
                        .hasAnyRole("ADMIN", "EMPLOYEE")
                        // 个人问答历史（仅本人会话）
                        .requestMatchers(HttpMethod.POST, "/api/qa/ask/stream")
                        .hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers("/api/qa/sessions/**").hasAnyRole("ADMIN", "EMPLOYEE")
                        // 反馈：员工提交/查看自己的；管理员处理
                        .requestMatchers(HttpMethod.PATCH, "/api/qa/admin/feedbacks/**").hasRole("ADMIN")
                        .requestMatchers("/api/qa/admin/feedbacks/**").hasRole("ADMIN")
                        .requestMatchers("/api/qa/feedbacks/**").hasAnyRole("ADMIN", "EMPLOYEE")
                        .requestMatchers("/api/eval/**").hasRole("ADMIN")
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) ->
                                writeJson(response, HttpServletResponse.SC_UNAUTHORIZED, "未登录或登录已失效"))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                writeJson(response, HttpServletResponse.SC_FORBIDDEN, "当前角色无权访问该接口"))
                )
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable());
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    private void writeJson(HttpServletResponse response, int status, String message) throws java.io.IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), Map.of(
                "status", status,
                "error", status == 401 ? "Unauthorized" : "Forbidden",
                "message", message
        ));
    }
}
