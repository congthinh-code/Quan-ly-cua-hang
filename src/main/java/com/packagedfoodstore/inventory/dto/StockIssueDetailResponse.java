package com.packagedfoodstore.inventory.dto;

import java.time.LocalDate;

/** Một dòng của phiếu xuất mà API và trang web hiển thị. */
public record StockIssueDetailResponse(
        Long id,
        Long batchId,
        String batchCode,
        LocalDate expiryDate,
        long quantity) {
}
