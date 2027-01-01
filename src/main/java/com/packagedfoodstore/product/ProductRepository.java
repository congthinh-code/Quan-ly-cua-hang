package com.packagedfoodstore.product;

import org.salespointframework.catalog.Catalog;
import org.salespointframework.catalog.Product;

/**
 * Danh mục sản phẩm, dùng nguyên các hàm của {@link Catalog} do Salespoint
 * cung cấp.
 */
public interface ProductRepository extends Catalog<Product> {
}