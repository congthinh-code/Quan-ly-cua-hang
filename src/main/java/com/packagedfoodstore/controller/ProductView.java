package com.packagedfoodstore.controller;

import java.math.BigDecimal;
import java.util.List;

import org.salespointframework.catalog.Product;

import com.packagedfoodstore.product.ProductPackaging;

// Dữ liệu sản phẩm mà các trang Thymeleaf hiển thị
public record ProductView(
    String id,
    String name,
    BigDecimal price,
    List<String> categories,
    String saleUnit,
    String packaging
) {

    // packaging là null khi sản phẩm chưa khai báo quy cách
    static ProductView of(Product product, ProductPackaging packaging) {
        return new ProductView(
            product.getId().toString(),
            product.getName(),
            product.getPrice().getNumber()
                .numberValueExact(BigDecimal.class),
            product.getCategories().stream().sorted().toList(),
            packaging == null ? null : packaging.getSaleUnit(),
            packaging == null ? null : packaging.getPackaging()
        );
    }
}
