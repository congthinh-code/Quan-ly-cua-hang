package com.packagedfoodstore.common;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Không tìm thấy dữ liệu được yêu cầu, API và trang web đều trả về 404. */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class ResourceNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Tạo lỗi với lý do cho người dùng.
     *
     * @param message lý do, được hiển thị cho người dùng
     */
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
