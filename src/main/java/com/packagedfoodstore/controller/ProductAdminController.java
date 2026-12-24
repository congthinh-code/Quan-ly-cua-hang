package com.packagedfoodstore.controller;

import org.salespointframework.catalog.Product;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.product.ProductService;

import jakarta.servlet.http.HttpServletResponse;

// Các trang quản lý sản phẩm, SecurityConfig chỉ cho ADMIN truy cập /admin/**
@Controller
@RequestMapping("/admin/products")
public class ProductAdminController {

    private final ProductService productService;

    public ProductAdminController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        return showForm(model, null, ProductForm.empty());
    }

    @PostMapping
    public String create(
            @ModelAttribute("form") ProductForm form,
            Model model,
            HttpServletResponse response,
            RedirectAttributes redirect) {

        try {
            Product product = productService.createProduct(
                form.name(), form.parsedPrice(), form.parsedCategories());

            return showSaved(redirect, product, "Đã thêm sản phẩm.");
        } catch (InvalidInputException exception) {
            return showError(model, response, null, form, exception);
        }
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable("id") String id, Model model) {

        ProductView product = ProductView.of(productService.getById(id));

        return showForm(model, id, ProductForm.of(product));
    }

    @PostMapping("/{id}")
    public String update(
            @PathVariable("id") String id,
            @ModelAttribute("form") ProductForm form,
            Model model,
            HttpServletResponse response,
            RedirectAttributes redirect) {

        try {
            Product product = productService.updateProduct(
                id, form.name(), form.parsedPrice(), form.parsedCategories());

            return showSaved(redirect, product, "Đã lưu thay đổi.");
        } catch (InvalidInputException exception) {
            return showError(model, response, id, form, exception);
        }
    }

    // productId là null khi thêm sản phẩm mới
    private String showForm(Model model, String productId, ProductForm form) {
        model.addAttribute("productId", productId);
        model.addAttribute("form", form);

        return "admin/product-form";
    }

    // Hiện lại form cùng nội dung đã nhập và lý do bị từ chối
    private String showError(
            Model model,
            HttpServletResponse response,
            String productId,
            ProductForm form,
            InvalidInputException exception) {

        response.setStatus(HttpStatus.BAD_REQUEST.value());
        model.addAttribute("error", exception.getMessage());

        return showForm(model, productId, form);
    }

    // Chuyển trang sau khi lưu để tải lại trang không gửi form lần nữa
    private String showSaved(
            RedirectAttributes redirect, Product product, String message) {

        redirect.addAttribute("id", product.getId().toString());
        redirect.addFlashAttribute("message", message);

        return "redirect:/catalog/{id}";
    }
}
