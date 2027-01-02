package com.packagedfoodstore.product;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Đơn vị bán (hộp, gói, lon...) và quy cách đóng gói của một sản phẩm.
 * Quantity và Metric của Salespoint chỉ có đơn vị đo như cái, lít, kilôgam,
 * không có chỗ lưu quy cách. Dữ liệu nằm ở bảng riêng, không sửa bảng product.
 */
@Entity
@Table(name = "product_packaging")
public class ProductPackaging {

    @Id
    @Column(name = "product_id", length = 100)
    private String productId;

    @Column(name = "sale_unit", length = 30, columnDefinition = "NVARCHAR(30)")
    private String saleUnit;

    @Column(name = "packaging", length = 100, columnDefinition = "NVARCHAR(100)")
    private String packaging;

    protected ProductPackaging() {
        // Constructor dành cho JPA
    }

    public ProductPackaging(
            String productId, String saleUnit, String packaging) {

        this.productId = productId;
        this.saleUnit = saleUnit;
        this.packaging = packaging;
    }

    public String getProductId() {
        return productId;
    }

    public String getSaleUnit() {
        return saleUnit;
    }

    public String getPackaging() {
        return packaging;
    }
}
