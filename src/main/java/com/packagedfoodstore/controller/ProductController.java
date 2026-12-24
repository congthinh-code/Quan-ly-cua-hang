package com.packagedfoodstore.controller;

import java.math.BigDecimal;
import java.util.List;

import org.salespointframework.catalog.Product;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.packagedfoodstore.product.ProductService;

@RestController
@RequestMapping("/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    // API lấy danh sách sản phẩm
    @GetMapping
    public List<ProductResponse> getAllProducts() {

        return productService.findAll()
            .stream()
            .map(this::toResponse)
            .toList();
    }

    // API xem chi tiết sản phẩm
    @GetMapping("/{id}")
    public ProductResponse getProduct(@PathVariable("id") String id) {
        return toResponse(productService.getById(id));
    }

    // API tạo sản phẩm
    @PostMapping
    public ProductResponse createProduct(
            @RequestBody CreateProductRequest request) {

        Product product = productService.createProduct(
            request.name(),
            request.price(),
            request.categories()
        );

        return toResponse(product);
    }

    // Chuyển Product Salespoint thành response
    private ProductResponse toResponse(Product product) {

        return new ProductResponse(
            product.getId().toString(),
            product.getName(),
            product.getPrice().getNumber()
                .numberValueExact(BigDecimal.class),
            product.getPrice().getCurrency().getCurrencyCode(),
            product.getCategories().toList()
        );
    }

    public record CreateProductRequest(
        String name,
        BigDecimal price,
        List<String> categories
    ) {}

    public record ProductResponse(
        String id,
        String name,
        BigDecimal price,
        String currency,
        List<String> categories
    ) {}
}