package com.packagedfoodstore.common;

/** Thao tác xung đột với dữ liệu đang có, API trả về 409. */
public class ConflictException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Tạo lỗi với lý do cho người dùng.
     *
     * @param message lý do, được hiển thị cho người dùng
     */
    public ConflictException(String message) {
        super(message);
    }

    /**
     * Tạo lỗi kèm nguyên nhân gốc.
     *
     * @param message lý do, được hiển thị cho người dùng
     * @param cause lỗi gốc, dùng để ghi log
     */
    public ConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
