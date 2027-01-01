package com.packagedfoodstore.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Mã sản phẩm và trạng thái kinh doanh.
 *
 * <p>{@code Product} của Salespoint chỉ có mã UUID và không có trạng thái.
 * Hai thông tin này nằm ở bảng riêng để không phải sửa bảng product.
 */
@Entity
@Table(name = "product_sale_info")
public class ProductSaleInfo {

    @Id
    @Column(name = "product_id", length = 100)
    private String productId;

    @Column(name = "code", nullable = false, unique = true, length = 20)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProductStatus status;

    protected ProductSaleInfo() {
        // Constructor dành cho JPA
    }

    public ProductSaleInfo(String productId, String code) {
        this.productId = productId;
        this.code = code;
        this.status = ProductStatus.ACTIVE;
    }

    public String getProductId() {
        return productId;
    }

    public String getCode() {
        return code;
    }

    public ProductStatus getStatus() {
        return status;
    }

    void changeCode(String newCode) {
        this.code = newCode;
    }

    void changeStatus(ProductStatus newStatus) {
        this.status = newStatus;
    }
}
