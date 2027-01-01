package com.packagedfoodstore.product;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** Khi khởi động, cấp mã cho các sản phẩm tạo trước khi có mã sản phẩm. */
@Component
public class ProductCodeInitializer implements CommandLineRunner {

    private final ProductService productService;

    public ProductCodeInitializer(ProductService productService) {
        this.productService = productService;
    }

    @Override
    public void run(String... args) {
        productService.assignMissingCodes();
    }
}
