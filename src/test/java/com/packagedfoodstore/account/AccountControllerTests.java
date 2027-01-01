package com.packagedfoodstore.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

// Kiểm tra quản lý tài khoản nhân viên bằng đăng nhập thật
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountControllerTests {

    private static final String PASSWORD = "mat-khau-thu";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountManagement userAccountManagement;

    private String username;

    @BeforeEach
    void setUp() {
        username = "nv-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void createdStaffCanLogInAndSellButNotManage() throws Exception {
        create(username, PASSWORD)
            .andExpect(flash().attribute(
                    "message", "Đã tạo tài khoản nhân viên."));

        var session = (MockHttpSession) mockMvc
            .perform(formLogin().user(username).password(PASSWORD))
            .andExpect(authenticated().withRoles("STAFF"))
            .andReturn().getRequest().getSession();

        mockMvc.perform(get("/sales").session(session))
            .andExpect(status().isOk());
        for (var page : new String[] {
                "/inventory", "/admin/products/new", "/admin/accounts"}) {
            mockMvc.perform(get(page).session(session))
                .andExpect(status().isForbidden());
        }
    }

    @Test
    void passwordIsStoredEncrypted() throws Exception {
        create(username, PASSWORD);

        var stored = userAccountManagement.findByUsername(username)
            .orElseThrow().getPassword().toString();

        assertThat(stored).doesNotContain(PASSWORD);
    }

    @Test
    void lockedStaffCannotLogInUntilUnlocked() throws Exception {
        create(username, PASSWORD);

        change(username, "disable");
        mockMvc.perform(formLogin().user(username).password(PASSWORD))
            .andExpect(unauthenticated());

        // Phiên đăng nhập có từ trước cũng không bán tiếp được
        mockMvc.perform(get("/sales/history").with(user(username).roles("STAFF")))
            .andExpect(status().isForbidden());

        change(username, "enable");
        mockMvc.perform(formLogin().user(username).password(PASSWORD))
            .andExpect(authenticated());
    }

    @Test
    void invalidAccountShowsReason() throws Exception {
        create(username, PASSWORD);

        create(username.toUpperCase(), PASSWORD)
            .andExpect(status().isBadRequest())
            .andExpect(content().string(
                    containsString("Tên đăng nhập đã tồn tại")));
        create("a b", PASSWORD).andExpect(status().isBadRequest());
        create("nhanvien-moi", "123")
            .andExpect(status().isBadRequest())
            .andExpect(content().string(containsString("Mật khẩu phải dài")))
            .andExpect(content().string(not(containsString("value=\"123\""))));
    }

    @Test
    void managerAccountCannotBeLocked() throws Exception {
        change("admin", "disable")
            .andExpect(flash().attributeExists("error"));

        assertThat(userAccountManagement.findByUsername("admin")
            .orElseThrow().isEnabled()).isTrue();
    }

    @Test
    void staffCannotCreateAccounts() throws Exception {
        mockMvc.perform(post("/admin/accounts")
                .with(user("nhan-vien").roles("STAFF")).with(csrf())
                .param("username", username).param("password", PASSWORD))
            .andExpect(status().isForbidden());

        assertThat(userAccountManagement.findByUsername(username)).isEmpty();
    }

    private ResultActions create(String name, String password)
            throws Exception {

        return mockMvc.perform(post("/admin/accounts").with(admin()).with(csrf())
                .param("username", name).param("password", password));
    }

    private ResultActions change(String name, String action) throws Exception {
        return mockMvc.perform(post("/admin/accounts/{name}/{action}",
                name, action).with(admin()).with(csrf()));
    }

    private static RequestPostProcessor admin() {
        return user("admin").roles("ADMIN");
    }
}
