package com.packagedfoodstore.product;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductPackagingRepository
        extends JpaRepository<ProductPackaging, String> {
}
