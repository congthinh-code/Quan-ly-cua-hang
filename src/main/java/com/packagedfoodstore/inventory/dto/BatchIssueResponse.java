package com.packagedfoodstore.inventory.dto;

import java.time.LocalDateTime;

/** Một lần xuất hàng từ một lô. */
public record BatchIssueResponse(
        String issueCode,
        LocalDateTime issueDate,
        String issueType,
        String note,
        long quantity) {

    /** Bản sao với ghi chú khác, để hiển thị. */
    public BatchIssueResponse withNote(String newNote) {
        return new BatchIssueResponse(
            issueCode, issueDate, issueType, newNote, quantity);
    }
}
