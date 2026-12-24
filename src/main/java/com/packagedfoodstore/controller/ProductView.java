package com.packagedfoodstore.controller;

import java.math.BigDecimal;
import java.util.List;

import org.salespointframework.catalog.Product;

// Dữ liệu sản phẩm mà các trang Thymeleaf hiển thị
public record ProductView(
    String id,
    String name,
    BigDecimal price,
    List<String> categories
) {

    static ProductView of(Product product) {
        return new ProductView(
            product.getId().toString(),
            product.getName(),
            product.getPrice().getNumber()
                .numberValueExact(BigDecimal.class),
            product.getCategories().stream().sorted().toList()
        );
    }
}
