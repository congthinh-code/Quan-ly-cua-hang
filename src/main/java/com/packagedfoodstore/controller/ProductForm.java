package com.packagedfoodstore.controller;

import java.math.BigDecimal;
import java.util.List;

import com.packagedfoodstore.common.InvalidInputException;

/**
 * Nội dung người dùng nhập trong form, giữ dạng chữ để hiện lại khi có lỗi.
 */
public record ProductForm(
    String code,
    String name,
    String price,
    String categories,
    String saleUnit,
    String packaging
) {

    static ProductForm empty() {
        return new ProductForm("", "", "", "", "", "");
    }

    static ProductForm of(ProductView product) {
        return new ProductForm(
            product.code(),
            product.name(),
            product.price().toPlainString(),
            String.join("\n", product.categories()),
            product.saleUnit(),
            product.packaging()
        );
    }

    /** Nhận cả 15000 và 15.000, dấu chấm chỉ là dấu phân cách hàng nghìn. */
    BigDecimal parsedPrice() {
        String text = price == null ? "" : price.trim();

        if (!text.matches("\\d+|\\d{1,3}(\\.\\d{3})+")) {
            throw new InvalidInputException(
                "Giá sản phẩm phải là số nguyên, ví dụ 15000 hoặc 15.000");
        }

        return new BigDecimal(text.replace(".", ""));
    }

    /** Mỗi dòng là một danh mục. */
    List<String> parsedCategories() {
        return categories == null ? List.of() : categories.lines().toList();
    }
}
