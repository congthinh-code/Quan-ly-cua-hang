package com.packagedfoodstore.controller;

import java.math.BigDecimal;
import java.util.List;

import org.salespointframework.catalog.Product;
import org.springframework.data.util.Streamable;
import org.springframework.web.bind.annotation.*;

import com.packagedfoodstore.product.ProductService;

@RestController
@RequestMapping("/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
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
    
 // API lấy danh sách sản phẩm
    @GetMapping
    public List<ProductResponse> getAllProducts() {

        return productService.findAll()
            .stream()
            .map(this::toResponse)
            .toList();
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
