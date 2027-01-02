package com.packagedfoodstore.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.salespointframework.inventory.UniqueInventory;
import org.salespointframework.inventory.UniqueInventoryItem;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.product.ProductService;

// Tổng trong Inventory của Salespoint phải luôn bằng tổng của các lô
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SalespointInventoryTests {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BatchService batchService;

    @Autowired
    private BatchRepository batchRepository;

    @Autowired
    private SalespointInventoryService inventoryService;

    @Autowired
    private UniqueInventory<UniqueInventoryItem> inventory;

    @Autowired
    private ProductService productService;

    @Autowired
    private TransactionTemplate transaction;

    private String productId;

    @BeforeEach
    void setUp() {
        productId = createProduct();
    }

    @Test
    void importAndEveryKindOfIssueKeepTotalsEqual() {
        importBatch(10);
        importBatch(5);
        assertTotal(15);

        batchService.issueStock(productId, 4, null);
        assertTotal(11);

        // Bán 8 sản phẩm lấy từ hai lô
        batchService.issueOrderStock(
            UUID.randomUUID().toString(), Map.of(productId, 8L));
        assertTotal(3);
    }

    @Test
    void expiredStockCountsUntilItIsDisposed() {
        importBatch(6);
        var expired = saveDirectly(-1, 4);
        inventoryService.synchronizeAll();
        assertTotal(10);

        batchService.disposeExpiredBatch(expired.getId(), null);
        assertTotal(6);
    }

    @Test
    void rejectedIssueChangesNothing() {
        importBatch(3);

        assertThatExceptionOfType(InvalidInputException.class)
            .isThrownBy(() -> batchService.issueStock(productId, 4, null));

        assertTotal(3);
    }

    @Test
    void rolledBackTransactionRestoresTotal() {
        importBatch(10);

        transaction.executeWithoutResult(status -> {
            batchService.issueStock(productId, 7, null);
            status.setRollbackOnly();
        });

        assertTotal(10);
    }

    @Test
    void batchesFromOldDatabaseAreAddedOnce() {
        saveDirectly(30, 12);
        saveDirectly(60, 8);
        assertThat(inventoryService.findTotals()).doesNotContainKey(productId);

        inventoryService.synchronizeAll();
        assertTotal(20);

        // Khởi động lại thì không cộng thêm lần nữa
        assertThat(inventoryService.synchronizeAll()).isZero();
        assertTotal(20);
    }

    @Test
    void firstChangeOfOldProductUsesItsBatches() {
        saveDirectly(30, 12);

        importBatch(3);

        assertTotal(15);
    }

    @Test
    void concurrentImportsAndIssuesLoseNothing() throws Exception {
        List<Runnable> tasks = new ArrayList<>();

        // Ba lần nhập đầu tiên cùng lúc chỉ tạo một dòng Inventory
        for (int i = 0; i < 3; i++) {
            tasks.add(() -> importBatch(10));
        }
        runTogether(tasks);
        assertTotal(30);

        tasks.clear();
        for (int i = 0; i < 3; i++) {
            tasks.add(() -> importBatch(5));
            tasks.add(() -> batchService.issueStock(productId, 4, null));
        }
        runTogether(tasks);
        assertTotal(33);
    }

    @Test
    void soldOutProductCanStillBeDeleted() {
        importBatch(2);
        batchService.issueStock(productId, 2, null);
        assertTotal(0);

        productService.deleteProduct(productId);

        assertThat(productService.findById(productId)).isEmpty();
        assertThat(inventoryService.findTotals()).doesNotContainKey(productId);
    }

    @Test
    void expiredBatchOfDeletedProductCanBeDisposed() {
        productService.deleteProduct(productId);
        var expired = saveDirectly(-1, 4);

        batchService.disposeExpiredBatch(expired.getId(), null);

        assertThat(batchRepository.findById(expired.getId()).orElseThrow()
            .getRemainingQuantity()).isZero();
    }

    @Test
    void dashboardShowsTotalOfEachProduct() throws Exception {
        importBatch(1234);

        mockMvc.perform(get("/inventory").with(user("admin").roles("ADMIN")))
            .andExpect(content().string(
                    containsString("Tồn kho theo sản phẩm")))
            .andExpect(content().string(containsString(">1234</td>")));
    }

    // So cả hai nơi lưu với con số mong đợi
    private void assertTotal(long expected) {
        var product = productService.getById(productId);

        assertThat(inventory.findByProduct(product).orElseThrow()
            .getQuantity()).isEqualTo(product.createQuantity(expected));
        assertThat(batchService.getTotalRemainingQuantity(productId))
            .isEqualTo(expected);
    }

    private void importBatch(long quantity) {
        batchService.importBatch(productId, "SI-" + UUID.randomUUID(),
                TODAY, TODAY.minusDays(10), TODAY.plusDays(90), quantity);
    }

    // Giả lập lô hàng có trước khi dùng Inventory
    private Batch saveDirectly(int daysToExpiry, long quantity) {
        return batchRepository.save(new Batch(
                productId, "SI-" + UUID.randomUUID(), TODAY,
                TODAY.minusDays(30), TODAY.plusDays(daysToExpiry), quantity));
    }

    private String createProduct() {
        return productService.createProduct(
                "Hàng Inventory " + UUID.randomUUID(),
                new BigDecimal("10000"), List.of())
            .getId().toString();
    }

    private static void runTogether(List<Runnable> tasks) throws Exception {
        try (var executor = Executors.newFixedThreadPool(tasks.size())) {
            List<Future<?>> results = new ArrayList<>();
            tasks.forEach(task -> results.add(executor.submit(task)));

            for (var result : results) {
                result.get();
            }
        }
    }
}
