package com.packagedfoodstore.product;

/** Trạng thái kinh doanh của sản phẩm. */
public enum ProductStatus {

    /** Đang bán: được thêm vào giỏ hàng và nhập kho. */
    ACTIVE,

    /** Ngừng kinh doanh: vẫn xem được, nhưng không bán và không nhập thêm. */
    DISCONTINUED
}
