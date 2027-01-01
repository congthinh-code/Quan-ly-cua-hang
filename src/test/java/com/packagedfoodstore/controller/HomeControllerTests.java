package com.packagedfoodstore.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HomeControllerTests {

    private static final String CUSTOMER = "home-test-customer";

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
    void anonymousSeesLoginLink() throws Exception {
        mockMvc.perform(get("/"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("href=\"/login\"")))
            .andExpect(content().string(not(containsString("Đăng xuất"))));
    }

    @Test
    void adminSeesOwnNameAndRole() throws Exception {
        mockMvc.perform(get("/").with(account(adminUsername)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(">" + adminUsername + "<")))
            .andExpect(content().string(containsString(">ADMIN<")))
            .andExpect(content().string(containsString("Đăng xuất")));
    }

    @Test
    void customerSeesOwnRoleButNotAdmin() throws Exception {
        mockMvc.perform(get("/").with(account(CUSTOMER)))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(">" + CUSTOMER + "<")))
            .andExpect(content().string(containsString(">CUSTOMER<")))
            .andExpect(content().string(not(containsString("ADMIN"))));
    }

    @Test
    void menuMatchesRole() throws Exception {
        mockMvc.perform(get("/"))
            .andExpect(content().string(not(containsString("href=\"/sales\""))))
            .andExpect(content().string(not(containsString("href=\"/inventory\""))));

        mockMvc.perform(get("/").with(account(CUSTOMER)))
            .andExpect(content().string(containsString("href=\"/sales\"")))
            .andExpect(content().string(not(containsString("href=\"/inventory\""))));

        mockMvc.perform(get("/").with(account(adminUsername)))
            .andExpect(content().string(containsString("href=\"/sales\"")))
            .andExpect(content().string(containsString("href=\"/inventory\"")));
    }

    private RequestPostProcessor account(String username) {
        return user(userDetailsService.loadUserByUsername(username));
    }
}