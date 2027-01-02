package com.packagedfoodstore.product;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập mã và trạng thái kinh doanh của sản phẩm. */
public interface ProductSaleInfoRepository
        extends JpaRepository<ProductSaleInfo, String> {

    /** Tìm theo mã sản phẩm, dùng để phát hiện mã trùng. */
    Optional<ProductSaleInfo> findByCode(String code);
}
