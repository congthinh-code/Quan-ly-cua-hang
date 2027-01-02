package com.packagedfoodstore.inventory.dto;

/** Yêu cầu xuất kho thủ công. */
public record StockIssueRequest(
        String productId,
        long quantity,
        String note) {
}
