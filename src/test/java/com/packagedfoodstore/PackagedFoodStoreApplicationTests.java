package com.packagedfoodstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PackagedFoodStoreApplicationTests {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private UserAccountManagement userAccountManagement;

    @Autowired
    private MockMvc mockMvc;

    @Value("${APP_ADMIN_USERNAME}")
    private String adminUsername;

    // Xác nhận test đang dùng H2, không phải SQL Server
    @Test
    void usesInMemoryDatabase() throws Exception {
        try (var connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getURL())
                .startsWith("jdbc:h2:mem:");
        }
    }

    @Test
    void createsAdminAccountOnStartup() {
        var admin = userAccountManagement.findByUsername(adminUsername);

        assertThat(admin).isPresent();
        assertThat(admin.get().hasRole(Role.of("ADMIN"))).isTrue();
    }

    @Test
    void productListIsPublic() throws Exception {
        mockMvc.perform(get("/products"))
            .andExpect(status().isOk());
    }
}