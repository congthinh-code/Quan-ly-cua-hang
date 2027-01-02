package com.packagedfoodstore.inventory;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Một lô hàng của một sản phẩm, có hạn sử dụng và số lượng riêng.
 *
 * <p>Salespoint không có khái niệm lô, nên lớp này do nhóm viết. Tổng của các
 * lô được đồng bộ sang Inventory của Salespoint.
 *
 * @see SalespointInventoryService
 */
@Entity
@Table(name = "inventory_batches")
public class Batch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false, length = 100)
    private String productId;

    @Column(name = "batch_code", nullable = false, length = 50)
    private String batchCode;

    @Column(name = "import_date", nullable = false)
    private LocalDate importDate;

    @Column(name = "manufacture_date", nullable = false)
    private LocalDate manufactureDate;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "imported_quantity", nullable = false)
    private long importedQuantity;

    @Column(name = "remaining_quantity", nullable = false)
    private long remainingQuantity;

    protected Batch() {
        // Constructor dành cho JPA
    }

    /**
     * Tạo lô mới, số còn lại ban đầu bằng số nhập.
     *
     * @param productId ID sản phẩm
     * @param batchCode mã lô, không trùng
     * @param importDate ngày nhập kho
     * @param manufactureDate ngày sản xuất
     * @param expiryDate hạn sử dụng, ngày cuối cùng còn bán được
     * @param importedQuantity số lượng nhập
     */
    public Batch(
            String productId,
            String batchCode,
            LocalDate importDate,
            LocalDate manufactureDate,
            LocalDate expiryDate,
            long importedQuantity) {

        this.productId = productId;
        this.batchCode = batchCode;
        this.importDate = importDate;
        this.manufactureDate = manufactureDate;
        this.expiryDate = expiryDate;
        this.importedQuantity = importedQuantity;
        this.remainingQuantity = importedQuantity;
    }

    public Long getId() {
        return id;
    }

    public String getProductId() {
        return productId;
    }

    public String getBatchCode() {
        return batchCode;
    }

    public LocalDate getImportDate() {
        return importDate;
    }

    public LocalDate getManufactureDate() {
        return manufactureDate;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public long getImportedQuantity() {
        return importedQuantity;
    }

    public long getRemainingQuantity() {
        return remainingQuantity;
    }

    /**
     * Giảm số lượng còn lại khi xuất kho.
     *
     * @param quantity số lượng xuất, lớn hơn 0 và không quá số còn lại
     * @throws IllegalArgumentException khi số lượng không hợp lệ
     */
    public void decreaseRemainingQuantity(long quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException(
                "Số lượng xuất phải lớn hơn 0");
        }

        if (quantity > remainingQuantity) {
            throw new IllegalArgumentException(
                "Số lượng xuất vượt quá số lượng còn lại");
        }

        remainingQuantity -= quantity;
    }

    /**
     * Tăng số lượng còn lại khi hoàn trả hàng.
     *
     * @param quantity số lượng hoàn trả, lớn hơn 0
     * @throws IllegalArgumentException khi số lượng không hợp lệ
     */
    public void increaseRemainingQuantity(long quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException(
                "Số lượng hoàn trả phải lớn hơn 0");
        }

        remainingQuantity = Math.addExact(remainingQuantity, quantity);
    }
}
