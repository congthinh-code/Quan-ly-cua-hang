package com.packagedfoodstore.controller;

import org.salespointframework.catalog.Product;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.packagedfoodstore.product.ProductService;

/** Các trang xem sản phẩm, ai cũng mở được. */
@Controller
@RequestMapping("/catalog")
public class CatalogController {

    private final ProductService productService;

    public CatalogController(ProductService productService) {
        this.productService = productService;
    }

    /** Danh sách sản phẩm, tìm theo tên hoặc mã và lọc theo danh mục. */
    @GetMapping
    public String list(
            @RequestParam(name = "name", defaultValue = "") String name,
            @RequestParam(name = "category", defaultValue = "") String category,
            Model model) {

        model.addAttribute("products", productService.search(name, category)
            .stream()
            .map(this::toView)
            .toList());
        model.addAttribute("categories", productService.findAllCategories());
        model.addAttribute("name", name);
        model.addAttribute("category", category);

        return "catalog/list";
    }

    /** Chi tiết một sản phẩm, báo 404 nếu không có. */
    @GetMapping("/{id}")
    public String detail(@PathVariable("id") String id, Model model) {

        model.addAttribute("product",
            toView(productService.getById(id)));

        return "catalog/detail";
    }

    private ProductView toView(Product product) {
        return ProductView.of(product, productService);
    }
}
