package com.packagedfoodstore.product;

import java.math.BigDecimal;
import java.text.Collator;
import java.text.Normalizer;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import javax.money.Monetary;
import javax.money.MonetaryAmount;

import org.javamoney.moneta.Money;
import org.salespointframework.catalog.Product;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.util.Streamable;
import org.springframework.stereotype.Service;

import com.packagedfoodstore.common.ConflictException;
import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.common.ResourceNotFoundException;

@Service
public class ProductService {

    static final int MAX_NAME_LENGTH = 100;
    static final int MAX_CATEGORY_LENGTH = 100;
    static final BigDecimal MAX_PRICE = new BigDecimal("1000000000");

    private final ProductRepository productRepository;
    private final List<ProductDeletionGuard> deletionGuards;

    public ProductService(
            ProductRepository productRepository,
            List<ProductDeletionGuard> deletionGuards) {

        this.productRepository = productRepository;
        this.deletionGuards = deletionGuards;
    }

    // Tạo sản phẩm
    public Product createProduct(
            String name,
            BigDecimal price,
            Collection<String> categories) {

        Product product = new Product(
            validateName(name),
            validatePrice(price)
        );

        validateCategories(categories).forEach(product::addCategory);

        return productRepository.save(product);
    }

    // Lấy toàn bộ sản phẩm
    public Streamable<Product> findAll() {
        return productRepository.findAll();
    }

    // Tìm gần đúng theo tên và lọc theo danh mục
    public List<Product> search(String name, String category) {

        Streamable<Product> products =
            category == null || category.isBlank()
                ? findAll()
                : productRepository.findByCategory(category.trim());

        String keyword = name == null ? "" : toSearchText(name);

        return products.stream()
            .filter(product ->
                toSearchText(product.getName()).contains(keyword))
            .sorted(Comparator.comparing(
                Product::getName, vietnameseOrder()))
            .toList();
    }

    // Lấy các danh mục đang có sản phẩm, xếp theo tên
    public List<String> findAllCategories() {
        return findAll().stream()
            .flatMap(product -> product.getCategories().stream())
            .distinct()
            .sorted(vietnameseOrder())
            .toList();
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

    // Lấy sản phẩm theo ID, báo lỗi 404 nếu không có
    public Product getById(String id) {
        return findById(id)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Không tìm thấy sản phẩm với ID: " + id
            ));
    }

    // Cập nhật sản phẩm
    public Product updateProduct(
            String id,
            String name,
            BigDecimal price,
            Collection<String> categories) {

        Product product = getById(id);

        String validName = validateName(name);
        MonetaryAmount validPrice = validatePrice(price);
        List<String> validCategories = validateCategories(categories);

        product.setName(validName);
        product.setPrice(validPrice);

        product.getCategories().toList()
            .forEach(product::removeCategory);
        validCategories.forEach(product::addCategory);

        return productRepository.save(product);
    }

    // Xóa sản phẩm: kiểm tra các điều kiện trước khi xóa
    public void deleteProduct(String id) {
        Product product = getById(id);

        // Kiểm tra tồn kho thông qua các guard được đăng ký
        for (ProductDeletionGuard guard : deletionGuards) {
            Optional<String> reason = guard.reasonNotToDelete(product);

            if (reason.isPresent()) {
            throw new ConflictException(reason.get(), null);
            }
        }

        try {
            productRepository.delete(product);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException(
                "Không thể xóa sản phẩm vì vẫn còn dữ liệu tồn kho",
                exception);
        }
    }

    // Thứ tự chữ cái tiếng Việt
    private static Comparator<Object> vietnameseOrder() {
        return Collator.getInstance(Locale.of("vi", "VN"));
    }

    // Bỏ dấu, chữ hoa và khoảng trắng thừa
    private static String toSearchText(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT)
            .replace('đ', 'd')
            .replaceAll("\\s+", " ")
            .trim();
    }

    private static String validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new InvalidInputException(
                "Tên sản phẩm không được để trống");
        }

        String trimmed = name.trim();

        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw new InvalidInputException(
                "Tên sản phẩm không được dài quá "
                    + MAX_NAME_LENGTH + " ký tự");
        }

        return trimmed;
    }

    private static MonetaryAmount validatePrice(BigDecimal price) {
        if (price == null || price.signum() <= 0) {
            throw new InvalidInputException(
                "Giá sản phẩm phải lớn hơn 0");
        }

        if (price.compareTo(MAX_PRICE) > 0) {
            throw new InvalidInputException(
                "Giá sản phẩm không được vượt quá 1.000.000.000 đồng");
        }

        if (price.stripTrailingZeros().scale() > 0) {
            throw new InvalidInputException(
                "Giá sản phẩm phải là số nguyên");
        }

        return Money.of(price, Monetary.getCurrency("VND"));
    }

    // Bỏ danh mục trống và danh mục trùng
    private static List<String> validateCategories(
            Collection<String> categories) {

        if (categories == null) {
            return List.of();
        }

        Map<String, String> unique = new LinkedHashMap<>();

        categories.stream()
            .filter(category -> category != null && !category.isBlank())
            .map(String::trim)
            .forEach(category -> unique.putIfAbsent(
                category.toLowerCase(Locale.ROOT), category));

        List<String> cleaned = List.copyOf(unique.values());

        if (cleaned.stream()
                .anyMatch(category -> category.length() > MAX_CATEGORY_LENGTH)) {
            throw new InvalidInputException(
                "Tên danh mục không được dài quá "
                    + MAX_CATEGORY_LENGTH + " ký tự");
        }

        return cleaned;
    }
}
