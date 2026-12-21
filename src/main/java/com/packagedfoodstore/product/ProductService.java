
package com.packagedfoodstore.product;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Optional;

import org.javamoney.moneta.Money;
import org.salespointframework.catalog.Product;
import org.springframework.stereotype.Service;
import org.springframework.data.util.Streamable;

import javax.money.Monetary;

@Service
public class ProductService {

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    public Product createProduct(
            String name,
            BigDecimal price,
            Collection<String> categories) {

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(
                "Tên sản phẩm không được để trống");
        }

        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                "Giá sản phẩm phải lớn hơn 0");
        }

        Product product = new Product(
            name.trim(),
            Money.of(price, Monetary.getCurrency("VND"))
        );

        if (categories != null) {
            categories.stream()
                .filter(category -> category != null && !category.isBlank())
                .map(String::trim)
                .distinct()
                .forEach(product::addCategory);
        }

        return productRepository.save(product);
    }
    
 // Lấy toàn bộ sản phẩm
    public Streamable<Product> findAll() {
        return productRepository.findAll();
    }

    // Tìm sản phẩm theo tên
    public Streamable<Product> searchByName(String name) {
        if (name == null || name.isBlank()) {
            return productRepository.findAll();
        }

        return productRepository.findByName(name.trim());
    }

    // Tìm sản phẩm theo danh mục
    public Streamable<Product> findByCategory(String category) {
        if (category == null || category.isBlank()) {
            return productRepository.findAll();
        }

        return productRepository.findByCategory(category.trim());
    }
    

 // Tìm sản phẩm theo ID
 public Optional<Product> findById(String id) {
     if (id == null || id.isBlank()) {
         return Optional.empty();
     }

     return productRepository.findById(
         Product.ProductIdentifier.of(id.trim())
     );
 }

 // Cập nhật sản phẩm
 public Product updateProduct(
         String id,
         String name,
         BigDecimal price,
         Collection<String> categories) {

     Product product = findById(id)
         .orElseThrow(() -> new IllegalArgumentException(
             "Không tìm thấy sản phẩm với ID: " + id
         ));

     if (name == null || name.isBlank()) {
         throw new IllegalArgumentException(
             "Tên sản phẩm không được để trống");
     }

     if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
         throw new IllegalArgumentException(
             "Giá sản phẩm phải lớn hơn 0");
     }

     product.setName(name.trim());

     product.setPrice(
         Money.of(price, Monetary.getCurrency("VND"))
     );

     // Thay thế danh mục cũ bằng danh mục mới
     product.getCategories().toList()
         .forEach(product::removeCategory);

     if (categories != null) {
         categories.stream()
             .filter(category -> category != null && !category.isBlank())
             .map(String::trim)
             .distinct()
             .forEach(product::addCategory);
     }

     return productRepository.save(product);
 }

}
