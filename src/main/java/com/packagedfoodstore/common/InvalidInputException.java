package com.packagedfoodstore.common;

/** Dữ liệu người dùng gửi lên không hợp lệ, API trả về 400. */
public class InvalidInputException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Tạo lỗi với lý do cho người dùng.
     *
     * @param message lý do, được hiển thị cho người dùng
     */
    public InvalidInputException(String message) {
        super(message);
    }
}