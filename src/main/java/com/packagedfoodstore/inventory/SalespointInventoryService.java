package com.packagedfoodstore.inventory;

import java.util.HashMap;
import java.util.Map;

import org.salespointframework.catalog.Product;
import org.salespointframework.inventory.UniqueInventory;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.packagedfoodstore.product.ProductService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/**
 * Giữ tổng tồn kho của từng sản phẩm trong Inventory của Salespoint.
 *
 * <p>Salespoint lưu mỗi sản phẩm một {@link UniqueInventoryItem} với một tổng
 * số lượng, không có lô và hạn sử dụng. Vì vậy hai phần bổ sung cho nhau:
 * {@link Batch} trả lời "hàng nằm ở lô nào, lô nào xuất trước", còn Inventory
 * trả lời "sản phẩm này còn tổng cộng bao nhiêu". Tổng gồm cả hàng hết hạn
 * chưa xuất hủy, vì số hàng đó vẫn nằm trong kho.
 *
 * <p>{@link BatchService} gọi lớp này trong cùng giao dịch với việc đổi lô,
 * nên hai con số cùng được lưu hoặc cùng được hoàn tác.
 *
 * <p>Cơ chế tự trừ kho của Salespoint khi hoàn tất đơn vẫn tắt
 * ({@code salespoint.inventory.disable-updates=true}) vì hai lý do: nó không
 * biết chọn lô theo FEFO, và khi hủy một đơn chưa thanh toán nó cộng hàng vào
 * kho dù đơn đó chưa từng trừ kho.
 */
@Service
@Transactional
public class SalespointInventoryService {

    private final UniqueInventory<UniqueInventoryItem> inventory;
    private final BatchRepository batchRepository;
    private final ProductService productService;
    private final EntityManager entityManager;

    public SalespointInventoryService(
            UniqueInventory<UniqueInventoryItem> inventory,
            BatchRepository batchRepository,
            ProductService productService,
            EntityManager entityManager) {

        this.inventory = inventory;
        this.batchRepository = batchRepository;
        this.productService = productService;
        this.entityManager = entityManager;
    }

    /**
     * Khóa sản phẩm đến hết giao dịch, để hai người cùng nhập hoặc xuất một
     * sản phẩm phải lần lượt và không ai ghi đè tổng của người kia.
     *
     * <p>Luôn gọi trước khi đọc hoặc lưu lô hàng. Mọi giao dịch khóa theo
     * cùng thứ tự (sản phẩm trước, lô sau) thì không chờ vòng tròn lẫn nhau.
     *
     * @param productId ID sản phẩm, bỏ qua nếu sản phẩm đã bị xóa
     */
    void lock(String productId) {
        productService.findById(productId)
            .map(entityManager::merge)
            .ifPresent(product -> entityManager.lock(
                product, LockModeType.PESSIMISTIC_WRITE));
    }

    /**
     * Cộng số hàng vừa nhập vào tổng tồn kho. Gọi sau khi đã lưu lô hàng.
     *
     * @param productId ID sản phẩm
     * @param quantity số lượng vừa nhập, lớn hơn 0
     */
    void increase(String productId, long quantity) {
        change(productId, quantity);
    }

    /**
     * Trừ số hàng vừa xuất khỏi tổng tồn kho. Gọi sau khi đã trừ các lô.
     *
     * @param productId ID sản phẩm
     * @param quantity số lượng vừa xuất, lớn hơn 0
     */
    void decrease(String productId, long quantity) {
        change(productId, -quantity);
    }

    private void change(String productId, long difference) {

        // Gửi thay đổi của các lô xuống database trước khi đọc lại
        entityManager.flush();

        lock(productId);
        Product product = productService.getById(productId);
        var existing = inventory.findByProduct(product);

        // Sản phẩm chưa có trong Inventory: lấy tổng từ các lô, tổng này đã
        // gồm thay đổi vừa rồi
        if (existing.isEmpty()) {
            matchBatches(product);
            return;
        }

        UniqueInventoryItem item = existing.get();
        entityManager.refresh(item);

        if (difference >= 0) {
            inventory.save(item.increaseQuantity(
                product.createQuantity(difference)));
            return;
        }

        var issued = product.createQuantity(-difference);

        if (item.hasSufficientQuantity(issued)) {
            inventory.save(item.decreaseQuantity(issued));
        } else {
            // Tổng bị lệch từ trước, các lô mới là số liệu gốc
            matchBatches(product);
        }
    }

    /**
     * So tổng tồn kho của mọi sản phẩm với các lô và sửa chỗ lệch.
     *
     * <p>Chạy khi khởi động, nên database đã có lô hàng từ trước cũng được
     * đưa vào Inventory. Các lô không bị thay đổi.
     *
     * @return số sản phẩm đã được thêm hoặc sửa tổng tồn kho
     */
    public int synchronizeAll() {

        int changed = 0;

        for (Product product : productService.findAll()) {
            if (matchBatches(product)) {
                changed++;
            }
        }

        return changed;
    }

    // Đặt tổng tồn kho bằng tổng số còn lại của các lô
    private boolean matchBatches(Product product) {

        long expected = batchRepository
            .findByProductId(product.getId().toString())
            .stream()
            .mapToLong(Batch::getRemainingQuantity)
            .sum();

        var existing = inventory.findByProduct(product);

        if (existing.isEmpty()) {
            if (expected == 0) {
                return false;
            }

            inventory.save(new UniqueInventoryItem(
                product, product.createQuantity(expected)));
            return true;
        }

        UniqueInventoryItem item = existing.get();
        long difference = expected - amountOf(item);

        if (difference > 0) {
            inventory.save(item.increaseQuantity(
                product.createQuantity(difference)));
        } else if (difference < 0) {
            inventory.save(item.decreaseQuantity(
                product.createQuantity(-difference)));
        }

        return difference != 0;
    }

    /**
     * Tổng tồn kho của từng sản phẩm, đọc từ Inventory của Salespoint.
     *
     * @return tổng số lượng tra theo ID sản phẩm; sản phẩm chưa từng nhập
     *         hàng thì không có trong kết quả
     */
    @Transactional(readOnly = true)
    public Map<String, Long> findTotals() {

        Map<String, Long> totals = new HashMap<>();

        for (UniqueInventoryItem item : inventory.findAll()) {
            totals.put(
                item.getProduct().getId().toString(), amountOf(item));
        }

        return totals;
    }

    /**
     * Cho biết Inventory của Salespoint có ghi nhận còn hàng hay không.
     *
     * @param product sản phẩm cần kiểm tra
     * @return {@code true} khi tổng tồn kho lớn hơn 0
     */
    @Transactional(readOnly = true)
    public boolean hasStock(Product product) {

        return inventory.findByProduct(product)
            .filter(item -> !item.getQuantity().isZeroOrNegative())
            .isPresent();
    }

    /**
     * Bỏ dòng tồn kho bằng 0 của sản phẩm sắp bị xóa, vì khóa ngoại của
     * Inventory không cho xóa sản phẩm khi dòng này còn tồn tại.
     *
     * @param product sản phẩm sắp bị xóa
     */
    void removeEmptyItem(Product product) {

        lock(product.getId().toString());

        inventory.findByProduct(product)
            .filter(item -> item.getQuantity().isZeroOrNegative())
            .ifPresent(inventory::delete);
    }

    private static long amountOf(UniqueInventoryItem item) {
        return item.getQuantity().getAmount().longValueExact();
    }
}
