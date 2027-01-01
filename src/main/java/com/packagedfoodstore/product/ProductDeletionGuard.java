package com.packagedfoodstore.product;

import java.util.Optional;

import org.salespointframework.catalog.Product;

// Module khác (kho, bán hàng) cài đặt interface này để từ chối việc xóa
// sản phẩm đang được dùng. Nhờ vậy module Product không phụ thuộc ngược
// vào các module đó.
public interface ProductDeletionGuard {

    // Trả về lý do không được xóa, hoặc rỗng nếu xóa được
    Optional<String> reasonNotToDelete(Product product);
}
