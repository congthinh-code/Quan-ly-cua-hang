package com.packagedfoodstore.inventory.dto;

import java.time.LocalDateTime;

/** Một lần xuất hàng từ một lô. */
public record BatchIssueResponse(
        String issueCode,
        LocalDateTime issueDate,
        String issueType,
        String note,
        long quantity) {
}
