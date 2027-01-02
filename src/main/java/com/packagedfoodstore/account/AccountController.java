package com.packagedfoodstore.account;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.packagedfoodstore.common.InvalidInputException;

import jakarta.servlet.http.HttpServletResponse;

/**
 * Trang quản lý tài khoản, SecurityConfig chỉ cho ADMIN truy cập /admin/**.
 */
@Controller
@RequestMapping("/admin/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("accounts", accountService.findAll());

        return "admin/accounts";
    }

    @PostMapping
    public String create(
            @RequestParam(name = "username", required = false) String username,
            @RequestParam(name = "password", required = false) String password,
            Model model,
            HttpServletResponse response,
            RedirectAttributes redirect) {

        try {
            accountService.createStaff(username, password);
        } catch (InvalidInputException exception) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            model.addAttribute("error", exception.getMessage());
            model.addAttribute("username", username);

            return list(model);
        }

        redirect.addFlashAttribute("message", "Đã tạo tài khoản nhân viên.");

        return "redirect:/admin/accounts";
    }

    @PostMapping("/{username}/disable")
    public String disable(
            @PathVariable("username") String username,
            RedirectAttributes redirect) {

        return changeEnabled(username, false, redirect);
    }

    @PostMapping("/{username}/enable")
    public String enable(
            @PathVariable("username") String username,
            RedirectAttributes redirect) {

        return changeEnabled(username, true, redirect);
    }

    private String changeEnabled(
            String username, boolean enabled, RedirectAttributes redirect) {

        try {
            accountService.setEnabled(username, enabled);
            redirect.addFlashAttribute("message", enabled
                ? "Đã mở khóa tài khoản." : "Đã khóa tài khoản.");
        } catch (InvalidInputException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }

        return "redirect:/admin/accounts";
    }
}
