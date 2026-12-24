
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
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(
            HttpSecurity http,
            UserDetailsService userDetailsService) throws Exception {

        // API quản lý sản phẩm
        RequestMatcher productApi = PathPatternRequestMatcher
                .withDefaults()
                .matcher("/products/**");

        // API quản lý kho
        RequestMatcher inventoryApi = PathPatternRequestMatcher
                .withDefaults()
                .matcher("/inventory/**");

                // Chỉ bỏ CSRF cho hai API POST
RequestMatcher inventoryBatchCreateApi = PathPatternRequestMatcher
        .withDefaults()
        .matcher(HttpMethod.POST, "/inventory/batches");

RequestMatcher inventoryIssueCreateApi = PathPatternRequestMatcher
        .withDefaults()
        .matcher(HttpMethod.POST, "/inventory/issues");

        // Nhận diện tất cả API cần trả lỗi JSON
        RequestMatcher apiMatcher = new OrRequestMatcher(
                productApi,
                inventoryApi
        );

        return http
                .userDetailsService(userDetailsService)

                // Bỏ CSRF cho API Inventory để kiểm thử bằng Postman.
                // Không áp dụng cách này nếu API dùng session cookie
                // trong môi trường triển khai thực tế.
                .csrf(csrf -> csrf
        .ignoringRequestMatchers(
                inventoryBatchCreateApi,
                inventoryIssueCreateApi
        )
)

                .authorizeHttpRequests(auth -> auth

                        // Cho phép trang lỗi hiển thị đúng mã lỗi gốc
                        .dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()

                        // Các trang công khai
                        .requestMatchers(
                                "/health",
                                "/",
                                "/login",
                                "/resources/**"
                        ).permitAll()

                        // Ai cũng được xem sản phẩm
                        .requestMatchers(
                                HttpMethod.GET,
                                "/products/**",
                                "/catalog/**"
                        ).permitAll()

                        // Thêm, sửa, xóa sản phẩm: chỉ ADMIN
                        .requestMatchers(productApi).hasRole("ADMIN")

                        // Các trang quản lý: chỉ ADMIN
                        .requestMatchers("/admin/**").hasRole("ADMIN")

                        // API quản lý kho: chỉ ADMIN
                        .requestMatchers(inventoryApi).hasRole("ADMIN")

                        // Các đường dẫn còn lại yêu cầu đăng nhập
                        .anyRequest().authenticated()
                )

                .exceptionHandling(errors -> errors

                        // Trang web: chuyển đến trang đăng nhập
                        .defaultAuthenticationEntryPointFor(
                                new LoginUrlAuthenticationEntryPoint("/login"),
                                new NegatedRequestMatcher(apiMatcher)
                        )

                        // Product API: trả JSON 401
                        .defaultAuthenticationEntryPointFor(
                                (request, response, exception) -> writeError(
                                        response,
                                        HttpStatus.UNAUTHORIZED,
                                        "Bạn cần đăng nhập để thực hiện thao tác này"
                                ),
                                productApi
                        )

                        // Inventory API: trả JSON 401
                        .defaultAuthenticationEntryPointFor(
                                (request, response, exception) -> writeError(
                                        response,
                                        HttpStatus.UNAUTHORIZED,
                                        "Bạn cần đăng nhập để thực hiện thao tác này"
                                ),
                                inventoryApi
                        )

                        // Trang web: hiển thị trang lỗi 403
                        .defaultAccessDeniedHandlerFor(
                                new AccessDeniedHandlerImpl(),
                                new NegatedRequestMatcher(apiMatcher)
                        )

                        // Product API: trả JSON 403
                        .defaultAccessDeniedHandlerFor(
                                (request, response, exception) -> writeError(
                                        response,
                                        HttpStatus.FORBIDDEN,
                                        exception instanceof CsrfException
                                                ? "Thiếu CSRF token hoặc token không hợp lệ"
                                                : "Bạn không có quyền thực hiện thao tác này"
                                ),
                                productApi
                        )

                        // Inventory API: trả JSON 403
                        .defaultAccessDeniedHandlerFor(
                                (request, response, exception) -> writeError(
                                        response,
                                        HttpStatus.FORBIDDEN,
                                        "Bạn không có quyền thực hiện thao tác này"
                                ),
                                inventoryApi
                        )
                )

                // Xác thực HTTP Basic cho Postman
                .httpBasic(Customizer.withDefaults())

                // Giữ đăng nhập bằng form cho giao diện web
                .formLogin(form -> form
        .loginPage("/login")
        .loginProcessingUrl("/login")
        .defaultSuccessUrl("/inventory", false)
        .failureUrl("/login?error")
        .permitAll()
)

                .logout(Customizer.withDefaults())

                .build();
    }

    // Trả lỗi theo cấu trúc JSON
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
