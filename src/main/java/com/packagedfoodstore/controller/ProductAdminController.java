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

import com.packagedfoodstore.common.ConflictException;
import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.product.ProductService;

import jakarta.servlet.http.HttpServletResponse;

/**
 * Các trang quản lý sản phẩm, SecurityConfig chỉ cho ADMIN truy cập /admin/**.
 */
@Controller
@RequestMapping("/admin/products")
public class ProductAdminController {

    private final ProductService productService;

    public ProductAdminController(ProductService productService) {
        this.productService = productService;
    }

    /** Mở form thêm sản phẩm. */
    @GetMapping("/new")
    public String newForm(Model model) {
        return showForm(model, null, ProductForm.empty());
    }

    /** Lưu sản phẩm mới, hoặc hiện lại form kèm lý do nếu dữ liệu sai. */
    @PostMapping
    public String create(
            @ModelAttribute("form") ProductForm form,
            Model model,
            HttpServletResponse response,
            RedirectAttributes redirect) {

        try {
            Product product = productService.createProduct(
                form.code(), form.name(),
                form.parsedPrice(), form.parsedCategories(),
                form.saleUnit(), form.packaging());

            return showSaved(redirect, product, "Đã thêm sản phẩm.");
        } catch (InvalidInputException exception) {
            return showError(model, response, null, form, exception);
        }
    }

    /** Mở form sửa với dữ liệu hiện tại của sản phẩm. */
    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable("id") String id, Model model) {

        ProductView product = view(id);

        return showForm(model, id, ProductForm.of(product));
    }

    /** Lưu thay đổi, hoặc hiện lại form kèm lý do nếu dữ liệu sai. */
    @PostMapping("/{id}")
    public String update(
            @PathVariable("id") String id,
            @ModelAttribute("form") ProductForm form,
            Model model,
            HttpServletResponse response,
            RedirectAttributes redirect) {

        try {
            Product product = productService.updateProduct(
                id, form.code(), form.name(),
                form.parsedPrice(), form.parsedCategories(),
                form.saleUnit(), form.packaging());

            return showSaved(redirect, product, "Đã lưu thay đổi.");
        } catch (InvalidInputException exception) {
            return showError(model, response, id, form, exception);
        }
    }

    /**
     * Ngừng kinh doanh: sản phẩm không bán được nữa nhưng dữ liệu còn nguyên.
     */
    @PostMapping("/{id}/discontinue")
    public String discontinue(
            @PathVariable("id") String id, RedirectAttributes redirect) {

        productService.discontinue(id);

        return showSaved(redirect, productService.getById(id),
            "Đã ngừng kinh doanh sản phẩm.");
    }

    /** Bán lại sản phẩm đã ngừng kinh doanh. */
    @PostMapping("/{id}/resume")
    public String resume(
            @PathVariable("id") String id, RedirectAttributes redirect) {

        productService.resume(id);

        return showSaved(redirect, productService.getById(id),
            "Đã bán lại sản phẩm.");
    }

    /** Trang hỏi lại trước khi xóa, chỉ mở trang thì chưa xóa gì. */
    @GetMapping("/{id}/delete")
    public String confirmDelete(@PathVariable("id") String id, Model model) {

        model.addAttribute("product", view(id));

        return "admin/product-delete";
    }

    /** Xóa sản phẩm, hoặc hiện lý do khi module khác còn dùng sản phẩm đó. */
    @PostMapping("/{id}/delete")
    public String delete(
            @PathVariable("id") String id,
            Model model,
            HttpServletResponse response,
            RedirectAttributes redirect) {

        try {
            productService.deleteProduct(id);
        } catch (ConflictException exception) {
            response.setStatus(HttpStatus.CONFLICT.value());
            model.addAttribute("error", exception.getMessage());

            return confirmDelete(id, model);
        }

        redirect.addFlashAttribute("message", "Đã xóa sản phẩm.");

        return "redirect:/catalog";
    }

    private ProductView view(String id) {
        return ProductView.of(productService.getById(id), productService);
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
