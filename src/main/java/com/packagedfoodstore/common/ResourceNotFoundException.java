package com.packagedfoodstore.common;

// Không tìm thấy dữ liệu được yêu cầu, API trả về 404
public class ResourceNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ResourceNotFoundException(String message) {
        super(message);
    }
}