package com.packagedfoodstore.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(
            HttpSecurity http,
            UserDetailsService userDetailsService) throws Exception {

        // Khớp cả /products và mọi đường dẫn con
        RequestMatcher productApi = PathPatternRequestMatcher
                .withDefaults()
                .matcher("/products/**");

        return http
                .userDetailsService(userDetailsService)

                .authorizeHttpRequests(auth -> auth
                        // Cho phép trang lỗi hiển thị đúng mã lỗi gốc
                        .dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()

                        .requestMatchers(
                                "/health",
                                "/",
                                "/login",
                                "/resources/**"
                        ).permitAll()

                        // Ai cũng xem được sản phẩm
                        .requestMatchers(
                                HttpMethod.GET,
                                "/products/**",
                                "/catalog/**"
                        ).permitAll()

                        // Thêm, sửa, xóa sản phẩm: chỉ ADMIN
                        .requestMatchers(productApi).hasRole("ADMIN")

                        // Các trang quản lý: chỉ ADMIN
                        .requestMatchers("/admin/**").hasRole("ADMIN")

                        .anyRequest().authenticated()
                )

                .exceptionHandling(errors -> errors
                        // Trang web: chuyển sang trang đăng nhập
                        .defaultAuthenticationEntryPointFor(
                                new LoginUrlAuthenticationEntryPoint("/login"),
                                new NegatedRequestMatcher(productApi)
                        )

                        // API: trả JSON 401 thay vì trang đăng nhập
                        .defaultAuthenticationEntryPointFor(
                                (request, response, exception) -> writeError(
                                        response,
                                        HttpStatus.UNAUTHORIZED,
                                        "Bạn cần đăng nhập để thực hiện thao tác này"),
                                productApi
                        )

                        // Trang web: hiện trang lỗi 403. Nếu bỏ dòng này,
                        // phần trả JSON bên dưới sẽ áp dụng cho cả trang web
                        .defaultAccessDeniedHandlerFor(
                                new AccessDeniedHandlerImpl(),
                                new NegatedRequestMatcher(productApi)
                        )

                        // API: trả JSON 403 khi thiếu quyền hoặc sai CSRF token
                        .defaultAccessDeniedHandlerFor(
                                (request, response, exception) -> writeError(
                                        response,
                                        HttpStatus.FORBIDDEN,
                                        exception instanceof CsrfException
                                                ? "Thiếu CSRF token hoặc token không hợp lệ"
                                                : "Bạn không có quyền thực hiện thao tác này"),
                                productApi
                        )
                )

                .formLogin(Customizer.withDefaults())
                .logout(Customizer.withDefaults())

                .build();
    }

    // Nội dung lỗi theo cấu trúc ProblemDetail
    private static void writeError(
            HttpServletResponse response,
            HttpStatus status,
            String detail) throws IOException {

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("""
                {"title":"%s","status":%d,"detail":"%s"}"""
                .formatted(status.getReasonPhrase(), status.value(), detail));
    }
}
