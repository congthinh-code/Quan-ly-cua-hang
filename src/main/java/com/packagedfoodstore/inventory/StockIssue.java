package com.packagedfoodstore.inventory;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Phiếu xuất kho.
 *
 * <p>Loại phiếu: {@code MANUAL} xuất thủ công, {@code ORDER} xuất cho đơn hàng,
 * {@code DISPOSAL} xuất hủy hàng hết hạn.
 */
@Entity
@Table(name = "stock_issues")
public class StockIssue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "issue_code", nullable = false, unique = true, length = 50)
    private String issueCode;

    @Column(name = "issue_date", nullable = false)
    private LocalDateTime issueDate;

    @Column(name = "issue_type", nullable = false, length = 30)
    private String issueType;

    @Column(name = "note", length = 500, columnDefinition = "NVARCHAR(500)")
    private String note;

    // Mã đơn hàng liên kết, NULL đối với phiếu xuất thủ công
    @Column(name = "order_id", length = 100)
    private String orderId;

    protected StockIssue() {
    }

    /** Constructor dành cho phiếu xuất thủ công. */
    public StockIssue(String issueCode, String issueType, String note) {
        this(issueCode, issueType, note, null);
    }

    /** Constructor dành cho phiếu xuất theo đơn hàng. */
    public StockIssue(
            String issueCode,
            String issueType,
            String note,
            String orderId) {

        this.issueCode = issueCode;
        this.issueType = issueType;
        this.note = note;
        this.orderId = orderId;
        this.issueDate = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getIssueCode() {
        return issueCode;
    }

    public LocalDateTime getIssueDate() {
        return issueDate;
    }

    public String getIssueType() {
        return issueType;
    }

    public String getNote() {
        return note;
    }

    public String getOrderId() {
        return orderId;
    }
}