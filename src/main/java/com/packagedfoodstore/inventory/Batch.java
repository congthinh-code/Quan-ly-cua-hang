package com.packagedfoodstore.inventory;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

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
    // Giảm số lượng khi xuất kho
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

// Tăng số lượng khi hoàn trả hàng
public void increaseRemainingQuantity(long quantity) {
    if (quantity <= 0) {
        throw new IllegalArgumentException(
            "Số lượng hoàn trả phải lớn hơn 0");
    }

    remainingQuantity = Math.addExact(remainingQuantity, quantity);
}
}
