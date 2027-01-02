package com.packagedfoodstore.controller;

import java.math.BigDecimal;
import java.util.List;

import org.salespointframework.catalog.Product;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.packagedfoodstore.product.ProductSaleInfo;
import com.packagedfoodstore.product.ProductService;

/**
 * REST API của sản phẩm, trả về JSON.
 *
 * <p>Ai cũng đọc được; thêm, sửa, xóa cần quyền ADMIN.
 */
@RestController
@RequestMapping("/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    /** API lấy danh sách, tìm theo tên hoặc mã và lọc theo danh mục. */
    @GetMapping
    public List<ProductResponse> getProducts(
            @RequestParam(name = "name", required = false) String name,
            @RequestParam(name = "category", required = false) String category) {

        return productService.search(name, category)
            .stream()
            .map(this::toResponse)
            .toList();
    }

    /** API xem chi tiết sản phẩm. */
    @GetMapping("/{id}")
    public ProductResponse getProduct(@PathVariable("id") String id) {
        return toResponse(productService.getById(id));
    }

    /** API tạo sản phẩm. */
    @PostMapping
    public ProductResponse createProduct(
            @RequestBody ProductRequest request) {

        Product product = productService.createProduct(
            request.code(),
            request.name(),
            request.price(),
            request.categories(),
            null,
            null
        );

        return toResponse(product);
    }

    /** API cập nhật sản phẩm. */
    @PutMapping("/{id}")
    public ProductResponse updateProduct(
            @PathVariable("id") String id,
            @RequestBody ProductRequest request) {

        Product product = productService.updateProduct(
            id,
            request.name(),
            request.price(),
            request.categories()
        );

        return toResponse(product);
    }

    /** API xóa sản phẩm, thành công thì trả 204 không có nội dung. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProduct(@PathVariable("id") String id) {
        productService.deleteProduct(id);
    }

    // Chuyển Product Salespoint thành response
    private ProductResponse toResponse(Product product) {

        String id = product.getId().toString();

        return new ProductResponse(
            id,
            productService.findSaleInfo(id)
                .map(ProductSaleInfo::getCode).orElse(null),
            product.getName(),
            product.getPrice().getNumber()
                .numberValueExact(BigDecimal.class),
            product.getPrice().getCurrency().getCurrencyCode(),
            product.getCategories().toList(),
            productService.isActive(id)
        );
    }

    /** Dùng chung cho tạo và cập nhật. Mã chỉ dùng khi tạo, có thể bỏ trống. */
    public record ProductRequest(
        String code,
        String name,
        BigDecimal price,
        List<String> categories
    ) {}

    /** Dữ liệu sản phẩm mà API trả về. */
    public record ProductResponse(
        String id,
        String code,
        String name,
        BigDecimal price,
        String currency,
        List<String> categories,
        boolean active
    ) {}
}
