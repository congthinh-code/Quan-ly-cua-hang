package com.packagedfoodstore.inventory.dto;

import java.time.LocalDateTime;
import java.util.List;

/** Phiếu xuất kèm các lô đã lấy hàng. */
public record StockIssueResponse(
        Long id,
        String issueCode,
        LocalDateTime issueDate,
        String issueType,
        String note,
        List<StockIssueDetailResponse> details) {
}
