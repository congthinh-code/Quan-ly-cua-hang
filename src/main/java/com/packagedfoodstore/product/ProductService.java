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
import java.util.function.Function;
import java.util.stream.Collectors;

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

/**
 * Nghiệp vụ sản phẩm: thêm, sửa, tìm kiếm, ngừng kinh doanh và xóa.
 * Các module khác luôn lấy sản phẩm qua lớp này.
 */
@Service
public class ProductService {

    static final int MAX_NAME_LENGTH = 100;
    static final int MAX_CATEGORY_LENGTH = 100;
    static final int MAX_UNIT_LENGTH = 30;
    static final int MAX_PACKAGING_LENGTH = 100;
    static final int MAX_CODE_LENGTH = 20;
    static final String CODE_PREFIX = "SP";
    static final BigDecimal MAX_PRICE = new BigDecimal("1000000000");

    private final ProductRepository productRepository;
    private final ObjectProvider<ProductDeletionGuard> deletionGuards;
    private final ProductPackagingRepository packagingRepository;
    private final ProductSaleInfoRepository saleInfoRepository;

    public ProductService(
            ProductRepository productRepository,
            ObjectProvider<ProductDeletionGuard> deletionGuards,
            ProductPackagingRepository packagingRepository,
            ProductSaleInfoRepository saleInfoRepository) {

        this.productRepository = productRepository;
        this.deletionGuards = deletionGuards;
        this.packagingRepository = packagingRepository;
        this.saleInfoRepository = saleInfoRepository;
    }

    /**
     * Tạo sản phẩm, mã được tự cấp.
     *
     * @param name tên sản phẩm, bắt buộc, tối đa 100 ký tự
     * @param price giá bằng đồng, là số nguyên lớn hơn 0
     * @param categories các danh mục, có thể rỗng
     * @return sản phẩm đã lưu
     * @throws InvalidInputException khi dữ liệu không hợp lệ
     */
    @Transactional
    public Product createProduct(
            String name,
            BigDecimal price,
            Collection<String> categories) {

        return createWithCode(null, name, price, categories);
    }

    private Product createWithCode(
            String code,
            String name,
            BigDecimal price,
            Collection<String> categories) {

        Product product = new Product(
            validateName(name),
            validatePrice(price)
        );

        validateCategories(categories).forEach(product::addCategory);

        Product saved = productRepository.save(product);
        saveCode(saved.getId().toString(), code);

        return saved;
    }

    /**
     * Tạo sản phẩm kèm đơn vị bán và quy cách, có thể để trống.
     *
     * @param name tên sản phẩm, bắt buộc, tối đa 100 ký tự
     * @param price giá bằng đồng, là số nguyên lớn hơn 0
     * @param categories các danh mục, có thể rỗng
     * @param saleUnit đơn vị bán, có thể để trống
     * @param packaging quy cách đóng gói, có thể để trống
     * @return sản phẩm đã lưu
     * @throws InvalidInputException khi dữ liệu không hợp lệ
     */
    @Transactional
    public Product createProduct(
            String name,
            BigDecimal price,
            Collection<String> categories,
            String saleUnit,
            String packaging) {

        return createProduct(
            null, name, price, categories, saleUnit, packaging);
    }

    /**
     * Tạo sản phẩm với mã tự chọn. Để trống mã thì hệ thống tự cấp.
     *
     * @param code mã sản phẩm, có thể để trống
     * @param name tên sản phẩm, bắt buộc, tối đa 100 ký tự
     * @param price giá bằng đồng, là số nguyên lớn hơn 0
     * @param categories các danh mục, có thể rỗng
     * @param saleUnit đơn vị bán, có thể để trống
     * @param packaging quy cách đóng gói, có thể để trống
     * @return sản phẩm đã lưu
     * @throws InvalidInputException khi dữ liệu không hợp lệ hoặc mã đã tồn tại
     */
    @Transactional
    public Product createProduct(
            String code,
            String name,
            BigDecimal price,
            Collection<String> categories,
            String saleUnit,
            String packaging) {

        Product product = createWithCode(code, name, price, categories);
        savePackaging(product, saleUnit, packaging);

        return product;
    }

    /** Lấy đơn vị bán và quy cách, rỗng nếu sản phẩm chưa khai báo. */
    public Optional<ProductPackaging> findPackaging(String productId) {
        return packagingRepository.findById(productId);
    }

    /** Lấy mã và trạng thái kinh doanh của một sản phẩm. */
    public Optional<ProductSaleInfo> findSaleInfo(String productId) {
        return saleInfoRepository.findById(productId);
    }

    /** Mã của mọi sản phẩm, tra theo ID. */
    public Map<String, String> findCodes() {
        return saleInfoRepository.findAll().stream()
            .collect(Collectors.toMap(
                ProductSaleInfo::getProductId, ProductSaleInfo::getCode));
    }

    /**
     * Sản phẩm chưa có thông tin trạng thái được coi là đang bán.
     *
     * @param productId ID sản phẩm
     * @return {@code false} khi sản phẩm đã ngừng kinh doanh
     */
    public boolean isActive(String productId) {
        return findSaleInfo(productId)
            .map(info -> info.getStatus() == ProductStatus.ACTIVE)
            .orElse(true);
    }

    /**
     * Ngừng kinh doanh. Sản phẩm và đơn hàng cũ vẫn được giữ nguyên.
     *
     * @param id ID sản phẩm
     * @throws ResourceNotFoundException khi không có sản phẩm này
     */
    @Transactional
    public void discontinue(String id) {
        changeStatus(id, ProductStatus.DISCONTINUED);
    }

    /**
     * Bán lại sản phẩm đã ngừng kinh doanh.
     *
     * @param id ID sản phẩm
     * @throws ResourceNotFoundException khi không có sản phẩm này
     */
    @Transactional
    public void resume(String id) {
        changeStatus(id, ProductStatus.ACTIVE);
    }

    private void changeStatus(String id, ProductStatus status) {
        String productId = getById(id).getId().toString();

        ProductSaleInfo info = findSaleInfo(productId)
            .orElseGet(() -> new ProductSaleInfo(productId, nextCode()));

        info.changeStatus(status);
        saleInfoRepository.save(info);
    }

    /** Cấp mã cho sản phẩm chưa có mã, theo thứ tự tên. */
    @Transactional
    public void assignMissingCodes() {
        Map<String, String> codes = findCodes();

        search(null, null).stream()
            .map(product -> product.getId().toString())
            .filter(id -> !codes.containsKey(id))
            .forEach(id -> saveCode(id, null));
    }

    /** Lấy toàn bộ sản phẩm. */
    public Streamable<Product> findAll() {
        return productRepository.findAll();
    }

    /**
     * Tìm trong các sản phẩm đang bán, dùng cho bán hàng và nhập kho.
     *
     * @param keyword một phần tên hoặc mã, để trống thì bỏ qua
     * @param category tên danh mục, để trống thì bỏ qua
     * @return các sản phẩm đang bán, xếp theo tên
     */
    public List<Product> searchForSale(String keyword, String category) {

        Map<String, ProductSaleInfo> infos = saleInfos();

        return search(keyword, category).stream()
            .filter(product -> {
                ProductSaleInfo info = infos.get(product.getId().toString());

                return info == null
                    || info.getStatus() == ProductStatus.ACTIVE;
            })
            .toList();
    }

    private Map<String, ProductSaleInfo> saleInfos() {
        return saleInfoRepository.findAll().stream()
            .collect(Collectors.toMap(
                ProductSaleInfo::getProductId, Function.identity()));
    }

    /**
     * Tìm gần đúng theo tên hoặc mã và lọc theo danh mục.
     *
     * @param nameOrCode một phần tên hoặc mã, không phân biệt dấu và chữ hoa
     * @param category tên danh mục, để trống thì bỏ qua
     * @return các sản phẩm phù hợp, kể cả đã ngừng kinh doanh, xếp theo tên
     */
    public List<Product> search(String nameOrCode, String category) {

        Streamable<Product> products =
            category == null || category.isBlank()
                ? findAll()
                : productRepository.findByCategory(category.trim());

        String keyword = nameOrCode == null ? "" : toSearchText(nameOrCode);
        Map<String, String> codes = findCodes();

        return products.stream()
            .filter(product ->
                toSearchText(product.getName()).contains(keyword)
                || toSearchText(codes.getOrDefault(
                    product.getId().toString(), "")).contains(keyword))
            .sorted(Comparator.comparing(
                Product::getName, vietnameseOrder()))
            .toList();
    }

    /** Lấy các danh mục đang có sản phẩm, xếp theo tên. */
    public List<String> findAllCategories() {
        return findAll().stream()
            .flatMap(product -> product.getCategories().stream())
            .distinct()
            .sorted(vietnameseOrder())
            .toList();
    }

    /** Tìm sản phẩm theo ID. */
    public Optional<Product> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }

        return productRepository.findById(
            Product.ProductIdentifier.of(id.trim())
        );
    }

    /**
     * Lấy sản phẩm theo ID, báo lỗi 404 nếu không có.
     *
     * @param id ID sản phẩm
     * @return sản phẩm
     * @throws ResourceNotFoundException khi không có sản phẩm này
     */
    public Product getById(String id) {
        return findById(id)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Không tìm thấy sản phẩm với ID: " + id
            ));
    }

    /**
     * Cập nhật sản phẩm.
     *
     * @param id ID sản phẩm
     * @param name tên sản phẩm, bắt buộc, tối đa 100 ký tự
     * @param price giá bằng đồng, là số nguyên lớn hơn 0
     * @param categories các danh mục, có thể rỗng
     * @return sản phẩm sau khi lưu
     * @throws InvalidInputException khi dữ liệu không hợp lệ
     * @throws ResourceNotFoundException khi không có sản phẩm này
     */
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

    /**
     * Cập nhật sản phẩm kèm đơn vị bán và quy cách.
     *
     * @param id ID sản phẩm
     * @param name tên sản phẩm, bắt buộc, tối đa 100 ký tự
     * @param price giá bằng đồng, là số nguyên lớn hơn 0
     * @param categories các danh mục, có thể rỗng
     * @param saleUnit đơn vị bán, có thể để trống
     * @param packaging quy cách đóng gói, có thể để trống
     * @return sản phẩm sau khi lưu
     * @throws InvalidInputException khi dữ liệu không hợp lệ
     * @throws ResourceNotFoundException khi không có sản phẩm này
     */
    @Transactional
    public Product updateProduct(
            String id,
            String name,
            BigDecimal price,
            Collection<String> categories,
            String saleUnit,
            String packaging) {

        return updateProduct(
            id, null, name, price, categories, saleUnit, packaging);
    }

    /**
     * Cập nhật sản phẩm và mã. Để trống mã thì giữ mã cũ.
     *
     * @param id ID sản phẩm
     * @param code mã sản phẩm, có thể để trống
     * @param name tên sản phẩm, bắt buộc, tối đa 100 ký tự
     * @param price giá bằng đồng, là số nguyên lớn hơn 0
     * @param categories các danh mục, có thể rỗng
     * @param saleUnit đơn vị bán, có thể để trống
     * @param packaging quy cách đóng gói, có thể để trống
     * @return sản phẩm sau khi lưu
     * @throws InvalidInputException khi dữ liệu không hợp lệ hoặc mã đã tồn tại
     * @throws ResourceNotFoundException khi không có sản phẩm này
     */
    @Transactional
    public Product updateProduct(
            String id,
            String code,
            String name,
            BigDecimal price,
            Collection<String> categories,
            String saleUnit,
            String packaging) {

        Product product = updateProduct(id, name, price, categories);
        saveCode(product.getId().toString(), code);
        savePackaging(product, saleUnit, packaging);

        return product;
    }

    private void saveCode(String productId, String code) {

        Optional<ProductSaleInfo> current = findSaleInfo(productId);
        String newCode;

        if (code == null || code.isBlank()) {
            if (current.isPresent()) {
                return;
            }
            newCode = nextCode();
        } else {
            newCode = validateCode(code);
        }

        saleInfoRepository.findByCode(newCode)
            .filter(info -> !info.getProductId().equals(productId))
            .ifPresent(info -> {
                throw new InvalidInputException(
                    "Mã sản phẩm đã tồn tại: " + newCode);
            });

        ProductSaleInfo info = current
            .orElseGet(() -> new ProductSaleInfo(productId, newCode));
        info.changeCode(newCode);

        try {
            saleInfoRepository.saveAndFlush(info);
        } catch (DataIntegrityViolationException exception) {
            // Hai người cùng lưu một mã, ràng buộc UNIQUE chặn người sau
            throw new InvalidInputException(
                "Mã sản phẩm đã tồn tại: " + newCode);
        }
    }

    // Số lớn nhất đang dùng cộng một: SP001, SP002...
    private String nextCode() {

        long last = saleInfoRepository.findAll().stream()
            .map(ProductSaleInfo::getCode)
            .filter(code -> code.matches(CODE_PREFIX + "\\d{1,15}"))
            .mapToLong(code ->
                Long.parseLong(code.substring(CODE_PREFIX.length())))
            .max()
            .orElse(0);

        return "%s%03d".formatted(CODE_PREFIX, last + 1);
    }

    private static String validateCode(String code) {
        String cleaned = code.trim().toUpperCase(Locale.ROOT);

        if (cleaned.length() > MAX_CODE_LENGTH
                || !cleaned.matches("[A-Z0-9-]+")) {
            throw new InvalidInputException(
                "Mã sản phẩm chỉ gồm chữ không dấu, số, dấu gạch ngang "
                    + "và dài tối đa " + MAX_CODE_LENGTH + " ký tự");
        }

        return cleaned;
    }

    private void savePackaging(
            Product product, String saleUnit, String packaging) {

        packagingRepository.save(new ProductPackaging(
            product.getId().toString(),
            optionalText(saleUnit, "Đơn vị bán", MAX_UNIT_LENGTH),
            optionalText(packaging, "Quy cách đóng gói", MAX_PACKAGING_LENGTH)
        ));
    }

    /**
     * Xóa hẳn sản phẩm tạo nhầm. Sản phẩm đã bán thì dùng discontinue.
     * Hỏi các module khác trước khi xóa,
     * ví dụ kho từ chối khi sản phẩm vẫn còn hàng trong lô.
     * Khóa ngoại trong database vẫn bảo vệ dữ liệu kho của Salespoint.
     *
     * @param id ID sản phẩm
     * @throws ConflictException khi sản phẩm còn hàng hoặc đã có trong đơn hàng
     * @throws ResourceNotFoundException khi không có sản phẩm này
     */
    @Transactional
    public void deleteProduct(String id) {
        Product product = getById(id);

        deletionGuards.orderedStream()
            .flatMap(guard -> guard.reasonNotToDelete(product).stream())
            .findFirst()
            .ifPresent(reason -> {
                throw new ConflictException(reason);
            });

        try {
            deletionGuards.orderedStream()
                .forEach(guard -> guard.beforeDelete(product));

            productRepository.delete(product);
            packagingRepository.deleteById(product.getId().toString());
            saleInfoRepository.deleteById(product.getId().toString());

            // Gửi lệnh xóa xuống database ngay để bắt lỗi khóa ngoại ở đây
            packagingRepository.flush();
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
