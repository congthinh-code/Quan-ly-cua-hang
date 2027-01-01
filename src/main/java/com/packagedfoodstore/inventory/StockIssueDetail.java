package com.packagedfoodstore.inventory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Một dòng của phiếu xuất: lấy bao nhiêu hàng từ lô nào. */
@Entity
@Table(name = "stock_issue_details")
public class StockIssueDetail {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_issue_id", nullable = false)
    private StockIssue stockIssue;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false)
    private Batch batch;

    @Column(name = "quantity", nullable = false)
    private long quantity;

    protected StockIssueDetail() {
        // Constructor dành cho JPA
    }

    /**
     * Tạo một dòng xuất kho.
     *
     * @param stockIssue phiếu xuất
     * @param batch lô hàng bị trừ
     * @param quantity số lượng lấy từ lô, lớn hơn 0
     */
    public StockIssueDetail(
            StockIssue stockIssue,
            Batch batch,
            long quantity) {

        if (stockIssue == null) {
            throw new IllegalArgumentException(
                "Phiếu xuất kho không được để trống");
        }

        if (batch == null) {
            throw new IllegalArgumentException(
                "Lô hàng không được để trống");
        }

        if (quantity <= 0) {
            throw new IllegalArgumentException(
                "Số lượng xuất phải lớn hơn 0");
        }

        this.stockIssue = stockIssue;
        this.batch = batch;
        this.quantity = quantity;
    }

    public Long getId() {
        return id;
    }

    public StockIssue getStockIssue() {
        return stockIssue;
    }

    public Batch getBatch() {
        return batch;
    }

    public long getQuantity() {
        return quantity;
    }
}
