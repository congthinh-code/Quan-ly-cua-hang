package com.packagedfoodstore.product;

import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập đơn vị bán và quy cách đóng gói của sản phẩm. */
public interface ProductPackagingRepository
        extends JpaRepository<ProductPackaging, String> {
}
