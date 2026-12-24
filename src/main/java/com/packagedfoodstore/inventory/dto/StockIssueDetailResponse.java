package com.packagedfoodstore.inventory.dto;

import java.time.LocalDate;

public record StockIssueDetailResponse(
        Long id,
        Long batchId,
        String batchCode,
        LocalDate expiryDate,
        long quantity) {
}
