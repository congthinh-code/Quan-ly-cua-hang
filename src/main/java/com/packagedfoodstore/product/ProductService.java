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
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.util.Streamable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.packagedfoodstore.common.ConflictException;
import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.common.ResourceNotFoundException;

@Service
public class ProductService {

    static final int MAX_NAME_LENGTH = 100;
    static final int MAX_CATEGORY_LENGTH = 100;
    static final int MAX_UNIT_LENGTH = 30;
    static final int MAX_PACKAGING_LENGTH = 100;
    static final BigDecimal MAX_PRICE = new BigDecimal("1000000000");

    private final ProductRepository productRepository;
    private final ObjectProvider<ProductDeletionGuard> deletionGuards;
    private final ProductPackagingRepository packagingRepository;

    public ProductService(
            ProductRepository productRepository,
            ObjectProvider<ProductDeletionGuard> deletionGuards,
            ProductPackagingRepository packagingRepository) {

        this.productRepository = productRepository;
        this.deletionGuards = deletionGuards;
        this.packagingRepository = packagingRepository;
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

    // Tạo sản phẩm kèm đơn vị bán và quy cách, có thể để trống
    @Transactional
    public Product createProduct(
            String name,
            BigDecimal price,
            Collection<String> categories,
            String saleUnit,
            String packaging) {

        Product product = createProduct(name, price, categories);
        savePackaging(product, saleUnit, packaging);

        return product;
    }

    // Lấy đơn vị bán và quy cách, rỗng nếu sản phẩm chưa khai báo
    public Optional<ProductPackaging> findPackaging(String productId) {
        return packagingRepository.findById(productId);
    }

    // Lấy toàn bộ sản phẩm
    public Streamable<Product> findAll() {
        return productRepository.findAll();
    }

    // Tìm gần đúng theo tên và lọc theo danh mục.
    // Điều kiện nào để trống thì được bỏ qua. Kết quả xếp theo tên.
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

        // Kiểm tra toàn bộ dữ liệu trước khi thay đổi sản phẩm
        String validName = validateName(name);
        MonetaryAmount validPrice = validatePrice(price);
        List<String> validCategories = validateCategories(categories);

        product.setName(validName);
        product.setPrice(validPrice);

        // Thay thế danh mục cũ bằng danh mục mới
        product.getCategories().toList()
            .forEach(product::removeCategory);
        validCategories.forEach(product::addCategory);

        return productRepository.save(product);
    }

    // Cập nhật sản phẩm kèm đơn vị bán và quy cách
    @Transactional
    public Product updateProduct(
            String id,
            String name,
            BigDecimal price,
            Collection<String> categories,
            String saleUnit,
            String packaging) {

        Product product = updateProduct(id, name, price, categories);
        savePackaging(product, saleUnit, packaging);

        return product;
    }

    private void savePackaging(
            Product product, String saleUnit, String packaging) {

        packagingRepository.save(new ProductPackaging(
            product.getId().toString(),
            optionalText(saleUnit, "Đơn vị bán", MAX_UNIT_LENGTH),
            optionalText(packaging, "Quy cách đóng gói", MAX_PACKAGING_LENGTH)
        ));
    }

    // Xóa sản phẩm (ngừng kinh doanh). Hỏi các module khác trước khi xóa,
    // ví dụ kho từ chối khi sản phẩm vẫn còn hàng trong lô.
    // Khóa ngoại trong database vẫn bảo vệ dữ liệu kho của Salespoint.
    public void deleteProduct(String id) {
        Product product = getById(id);

        deletionGuards.orderedStream()
            .flatMap(guard -> guard.reasonNotToDelete(product).stream())
            .findFirst()
            .ifPresent(reason -> {
                throw new ConflictException(reason);
            });

        try {
            productRepository.delete(product);
            packagingRepository.deleteById(product.getId().toString());
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException(
                "Không thể xóa sản phẩm vì vẫn còn dữ liệu tồn kho",
                exception);
        }
    }

    // Thứ tự chữ cái tiếng Việt, ví dụ "Đ" đứng sau "D"
    private static Comparator<Object> vietnameseOrder() {
        return Collator.getInstance(Locale.of("vi", "VN"));
    }

    // Bỏ dấu, chữ hoa và khoảng trắng thừa: "Bánh  Đậu" thành "banh dau"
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

    // Bỏ khoảng trắng thừa, ô để trống thì lưu là null
    private static String optionalText(
            String text, String label, int maxLength) {

        if (text == null || text.isBlank()) {
            return null;
        }

        String trimmed = text.trim();

        if (trimmed.length() > maxLength) {
            throw new InvalidInputException(
                label + " không được dài quá " + maxLength + " ký tự");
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

        // Tiền Việt Nam không có phần lẻ
        if (price.stripTrailingZeros().scale() > 0) {
            throw new InvalidInputException(
                "Giá sản phẩm phải là số nguyên");
        }

        return Money.of(price, Monetary.getCurrency("VND"));
    }

    // Bỏ danh mục trống và danh mục trùng.
    // SQL Server coi "Đồ hộp" và "đồ hộp" là trùng, nên chỉ giữ tên đầu tiên.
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
