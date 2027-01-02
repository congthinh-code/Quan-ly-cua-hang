package com.packagedfoodstore.controller;

import java.math.BigDecimal;
import java.util.List;

import org.salespointframework.catalog.Product;

import com.packagedfoodstore.product.ProductPackaging;
import com.packagedfoodstore.product.ProductSaleInfo;
import com.packagedfoodstore.product.ProductService;

/** Dữ liệu sản phẩm mà các trang Thymeleaf hiển thị. */
public record ProductView(
    String id,
    String code,
    String name,
    BigDecimal price,
    List<String> categories,
    String saleUnit,
    String packaging,
    boolean active
) {

    /** Mã, đơn vị và quy cách là null khi sản phẩm chưa khai báo. */
    static ProductView of(Product product, ProductService productService) {

        String id = product.getId().toString();
        var packaging = productService.findPackaging(id);

        return new ProductView(
            id,
            productService.findSaleInfo(id)
                .map(ProductSaleInfo::getCode).orElse(null),
            product.getName(),
            product.getPrice().getNumber()
                .numberValueExact(BigDecimal.class),
            product.getCategories().stream().sorted().toList(),
            packaging.map(ProductPackaging::getSaleUnit).orElse(null),
            packaging.map(ProductPackaging::getPackaging).orElse(null),
            productService.isActive(id)
        );
    }
}
