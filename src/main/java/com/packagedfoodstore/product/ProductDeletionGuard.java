package com.packagedfoodstore.product;

import java.util.Optional;

import org.salespointframework.catalog.Product;

/**
 * Module khác (kho, bán hàng) cài đặt interface này để từ chối việc xóa
 * sản phẩm đang được dùng. Nhờ vậy module Product không phụ thuộc ngược
 * vào các module đó.
 */
public interface ProductDeletionGuard {

    /**
     * Trả về lý do không được xóa, hoặc rỗng nếu xóa được.
     *
     * @param product sản phẩm người dùng muốn xóa
     * @return lý do từ chối để hiển thị, hoặc rỗng
     */
    Optional<String> reasonNotToDelete(Product product);

    /**
     * Dọn dữ liệu riêng của module ngay trước khi sản phẩm bị xóa.
     *
     * <p>Được gọi trong cùng giao dịch với việc xóa, sau khi mọi module đã
     * đồng ý. Mặc định không làm gì.
     *
     * @param product sản phẩm sắp bị xóa
     */
    default void beforeDelete(Product product) {
        // Phần lớn module không có dữ liệu cần dọn
    }
}
