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

    /** Bản sao với ghi chú khác, để hiển thị. */
    public StockIssueResponse withNote(String newNote) {
        return new StockIssueResponse(
            id, issueCode, issueDate, issueType, newNote, details);
    }
}
