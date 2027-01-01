
package com.packagedfoodstore.config;

import org.salespointframework.useraccount.Password;
import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class AdminInitializer implements CommandLineRunner {

    private final UserAccountManagement userAccountManagement;
    private final String username;
    private final String password;

    public AdminInitializer(
            UserAccountManagement userAccountManagement,
            @Value("${APP_ADMIN_USERNAME:admin}") String username,
            @Value("${APP_ADMIN_PASSWORD}") String password) {

        this.userAccountManagement = userAccountManagement;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(String... args) {

        if (userAccountManagement.findByUsername(username).isPresent()) {
            System.out.println("ADMIN account already exists.");
            return;
        }

        userAccountManagement.create(
                username,
                Password.UnencryptedPassword.of(password),
                Role.of("ADMIN")
        );

        System.out.println("ADMIN account created successfully.");
    }
}
