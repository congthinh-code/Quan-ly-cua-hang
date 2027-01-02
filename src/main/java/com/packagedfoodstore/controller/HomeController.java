package com.packagedfoodstore.controller;

import java.util.Optional;

import org.salespointframework.useraccount.Role;
import org.salespointframework.useraccount.UserAccount;
import org.salespointframework.useraccount.web.LoggedIn;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

/** Trang chủ, trang đăng nhập và địa chỉ kiểm tra ứng dụng đang chạy. */
@Controller
public class HomeController {

    /** Trả về một dòng chữ để biết ứng dụng đang chạy. */
    @GetMapping("/health")
    @ResponseBody
    public String health() {
        return "PackagedFoodStore is running!";
    }

    /** Trang đăng nhập. */
    @GetMapping("/login")
    public String login() {
        return "login";
    }

    /**
     * Trang chủ
     * currentUser rỗng khi người dùng chưa đăng nhập.
     */
    @GetMapping("/")
    public String home(
            @LoggedIn Optional<UserAccount> currentUser,
            Model model) {

        currentUser.ifPresent(account -> {
            model.addAttribute("username", account.getUsername());

            model.addAttribute(
                "roles",
                account.getRoles()
                    .map(Role::getName)
                    .stream()
                    .sorted()
                    .toList()
            );
        });

        return "home";
    }
}
