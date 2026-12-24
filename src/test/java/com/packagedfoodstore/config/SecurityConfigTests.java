package com.packagedfoodstore.config;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityConfigTests {

    private static final String CUSTOMER = "security-test-customer";

    private static final String PRODUCT_JSON = """
            {"name": "Bánh quy bơ", "price": 15000, "categories": ["Bánh kẹo"]}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountManagement userAccountManagement;

    @Autowired
    private UserDetailsService userDetailsService;

    @Value("${APP_ADMIN_USERNAME}")
    private String adminUsername;

    @BeforeEach
    void createCustomer() {
        if (userAccountManagement.findByUsername(CUSTOMER).isEmpty()) {
            userAccountManagement.create(
                    CUSTOMER,
                    UnencryptedPassword.of("test-only"),
                    Role.of("CUSTOMER"));
        }
    }

    @Test
    void adminCanCreateProduct() throws Exception {
        mockMvc.perform(post("/products")
                .with(account(adminUsername)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(PRODUCT_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Bánh quy bơ"));
    }

    @Test
    void customerCannotCreateUpdateOrDeleteProduct() throws Exception {
        mockMvc.perform(post("/products")
                .with(account(CUSTOMER)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(PRODUCT_JSON))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(put("/products/any-id")
                .with(account(CUSTOMER)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(PRODUCT_JSON))
            .andExpect(status().isForbidden());

        mockMvc.perform(delete("/products/any-id")
                .with(account(CUSTOMER)).with(csrf()))
            .andExpect(status().isForbidden());
    }

    @Test
    void anonymousCannotCreateUpdateOrDeleteProduct() throws Exception {
        mockMvc.perform(post("/products").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(PRODUCT_JSON))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(put("/products/any-id").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(PRODUCT_JSON))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/products/any-id").with(csrf()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void csrfTokenIsStillRequired() throws Exception {
        mockMvc.perform(post("/products")
                .with(account(adminUsername))
                .contentType(MediaType.APPLICATION_JSON).content(PRODUCT_JSON))
            .andExpect(status().isForbidden());
    }

    @Test
    void otherPagesStillRedirectAnonymousToLogin() throws Exception {
        mockMvc.perform(get("/any-protected-page"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login"));
    }

    // Dùng tài khoản Salespoint thật để kiểm tra cả cách ánh xạ Role
    private RequestPostProcessor account(String username) {
        return user(userDetailsService.loadUserByUsername(username));
    }
}