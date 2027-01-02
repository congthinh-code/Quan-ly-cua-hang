package com.packagedfoodstore.sales;

/** Một dòng hàng trong đơn, giữ tên và đơn giá tại thời điểm bán. */
public record OrderLineDto(
        String productId,
        String productName,
        String unitPrice,
        String quantity,
        String total
) {
}