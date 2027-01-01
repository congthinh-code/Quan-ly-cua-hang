package com.packagedfoodstore.inventory.dto;

import java.time.LocalDateTime;
import java.util.List;

public record StockIssueResponse(
        Long id,
        String issueCode,
        LocalDateTime issueDate,
        String issueType,
        String note,
        List<StockIssueDetailResponse> details) {
}
