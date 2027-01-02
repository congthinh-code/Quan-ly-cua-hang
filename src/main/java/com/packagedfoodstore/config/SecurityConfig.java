package com.packagedfoodstore.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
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
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Cấu hình đăng nhập và phân quyền ở phía máy chủ.
 *
 * <p>ADMIN quản lý sản phẩm, kho và tài khoản. ADMIN và STAFF được bán hàng.
 * Khách chưa đăng nhập chỉ xem được sản phẩm.
 */
@Configuration
public class SecurityConfig {

    /**
     * Khai báo quyền của từng đường dẫn, cách đăng nhập và cách báo lỗi.
     *
     * @param http đối tượng cấu hình của Spring Security
     * @param userDetailsService nguồn tài khoản do Salespoint cung cấp
     * @return chuỗi bộ lọc bảo mật của ứng dụng
     * @throws Exception khi cấu hình không hợp lệ
     */
    @Bean
    public SecurityFilterChain filterChain(
            HttpSecurity http,
            UserDetailsService userDetailsService) throws Exception {

        // API quản lý sản phẩm
        RequestMatcher productApi = PathPatternRequestMatcher
                .withDefaults()
                .matcher("/products/**");

        // Các trang web và API quản lý kho
        RequestMatcher inventory = PathPatternRequestMatcher
                .withDefaults()
                .matcher("/inventory/**");

        // Kho có cả trang web lẫn API dưới cùng đường dẫn. Trình duyệt gửi
        // Accept: text/html, còn Postman và các ứng dụng gọi API thì không.
        RequestMatcher api = request ->
                productApi.matches(request)
                || inventory.matches(request) && !acceptsHtml(request);

        // Postman đăng nhập bằng HTTP Basic trong từng yêu cầu nên không cần
        // CSRF token. Trang web lạ không thể tự gắn header Authorization.
        // Yêu cầu dùng cookie phiên đăng nhập vẫn phải có CSRF token.
        RequestMatcher inventoryApiWithBasicAuth = request ->
                "POST".equals(request.getMethod())
                && inventory.matches(request)
                && !acceptsHtml(request)
                && hasBasicAuth(request);

        return http
                .userDetailsService(userDetailsService)

                .csrf(csrf -> csrf
                        .ignoringRequestMatchers(inventoryApiWithBasicAuth))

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

                        // Quản lý kho: chỉ ADMIN
                        .requestMatchers(inventory).hasRole("ADMIN")

                        // Bán hàng và đơn hàng: quản lý và nhân viên
                        .requestMatchers("/sales/**")
                        .hasAnyRole("ADMIN", "STAFF")

                        // Các đường dẫn còn lại yêu cầu đăng nhập
                        .anyRequest().authenticated()
                )

                .exceptionHandling(errors -> errors

                        // Trang web: chuyển đến trang đăng nhập
                        .defaultAuthenticationEntryPointFor(
                                new LoginUrlAuthenticationEntryPoint("/login"),
                                new NegatedRequestMatcher(api)
                        )

                        // API: trả JSON 401
                        .defaultAuthenticationEntryPointFor(
                                (request, response, exception) -> writeError(
                                        response,
                                        HttpStatus.UNAUTHORIZED,
                                        "Bạn cần đăng nhập để thực hiện thao tác này"
                                ),
                                api
                        )

                        // Trang web: hiển thị trang lỗi 403
                        .defaultAccessDeniedHandlerFor(
                                new AccessDeniedHandlerImpl(),
                                new NegatedRequestMatcher(api)
                        )

                        // API: trả JSON 403
                        .defaultAccessDeniedHandlerFor(
                                (request, response, exception) -> writeError(
                                        response,
                                        HttpStatus.FORBIDDEN,
                                        exception instanceof CsrfException
                                                ? "Thiếu CSRF token hoặc token không hợp lệ"
                                                : "Bạn không có quyền thực hiện thao tác này"
                                ),
                                api
                        )
                )

                // Xác thực HTTP Basic cho Postman
                .httpBasic(Customizer.withDefaults())

                // Giữ đăng nhập bằng form cho giao diện web
                // Đăng nhập xong thì về trang chủ, vì trang kho chỉ dành cho ADMIN
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .defaultSuccessUrl("/", false)
                        .failureUrl("/login?error")
                        .permitAll())

                .logout(Customizer.withDefaults())

                .build();
    }

    private static boolean acceptsHtml(HttpServletRequest request) {
        String accept = request.getHeader(HttpHeaders.ACCEPT);

        return accept != null && accept.contains(MediaType.TEXT_HTML_VALUE);
    }

    private static boolean hasBasicAuth(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        return header != null
                && header.regionMatches(true, 0, "Basic ", 0, 6);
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
