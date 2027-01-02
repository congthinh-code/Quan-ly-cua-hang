package com.packagedfoodstore.inventory;

import java.util.Map;

/**
 * Module bán hàng cài đặt interface này để trang kho hiện mã đơn hàng dễ đọc.
 * Nhờ vậy module kho không phụ thuộc ngược vào module bán hàng.
 */
public interface OrderCodeProvider {

    /**
     * Mã dễ đọc của mọi đơn hàng, ví dụ {@code DH-001}.
     *
     * @return mã hiển thị, tra theo ID đơn hàng
     */
    Map<String, String> findOrderCodes();
}
