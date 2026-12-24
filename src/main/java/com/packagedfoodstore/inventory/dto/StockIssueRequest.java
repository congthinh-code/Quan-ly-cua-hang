package com.packagedfoodstore.inventory.dto;

public record StockIssueRequest(
        String productId,
        long quantity,
        String note) {
}
