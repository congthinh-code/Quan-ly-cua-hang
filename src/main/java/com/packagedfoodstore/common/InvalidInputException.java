package com.packagedfoodstore.common;

// Dữ liệu người dùng gửi lên không hợp lệ, API trả về 400
public class InvalidInputException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InvalidInputException(String message) {
        super(message);
    }
}