package com.packagedfoodstore.sales;

public record OrderLineDto(
        String productId,
        String productName,
        String unitPrice,
        String quantity,
        String total
) {
}