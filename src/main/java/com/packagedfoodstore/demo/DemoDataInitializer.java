package com.packagedfoodstore.demo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.salespointframework.useraccount.Password.UnencryptedPassword;
import org.salespointframework.useraccount.UserAccountManagement;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.packagedfoodstore.account.AccountService;
import com.packagedfoodstore.inventory.Batch;
import com.packagedfoodstore.inventory.BatchRepository;
import com.packagedfoodstore.inventory.BatchService;
import com.packagedfoodstore.inventory.SalespointInventoryService;
import com.packagedfoodstore.product.ProductService;

/**
 * Tạo dữ liệu mẫu để trình diễn.
 *
 * <p>Chỉ chạy với profile {@code demo}, và chỉ khi chưa có sản phẩm nào, nên
 * không bao giờ ghi lẫn vào dữ liệu thật. Hạn sử dụng tính theo ngày chạy
 * lần đầu để luôn có lô sắp hết hạn.
 */
@Component
@Profile("demo")
public class DemoDataInitializer implements CommandLineRunner {

    static final String MANAGER = "quanly";
    static final String STAFF = "nhanvien";

    private final ProductService productService;
    private final BatchService batchService;
    private final BatchRepository batchRepository;
    private final AccountService accountService;
    private final UserAccountManagement userAccountManagement;
    private final SalespointInventoryService inventoryService;

    public DemoDataInitializer(
            ProductService productService,
            BatchService batchService,
            BatchRepository batchRepository,
            AccountService accountService,
            UserAccountManagement userAccountManagement,
            SalespointInventoryService inventoryService) {

        this.productService = productService;
        this.batchService = batchService;
        this.batchRepository = batchRepository;
        this.accountService = accountService;
        this.userAccountManagement = userAccountManagement;
        this.inventoryService = inventoryService;
    }

    @Override
    @Transactional
    public void run(String... args) {

        if (!productService.findAll().isEmpty()) {
            return;
        }

        createAccounts();
        createProducts();

        // Lô hết hạn được lưu thẳng nên phải tính lại tổng tồn kho
        inventoryService.synchronizeAll();
    }

    // Mật khẩu mẫu, chỉ dùng cho bản trình diễn trên máy cá nhân
    private void createAccounts() {

        if (userAccountManagement.findByUsername(MANAGER).isEmpty()) {
            userAccountManagement.create(
                MANAGER,
                UnencryptedPassword.of("quanly123"),
                AccountService.ADMIN);
        }

        if (userAccountManagement.findByUsername(STAFF).isEmpty()) {
            accountService.createStaff(STAFF, "nhanvien123");
        }
    }

    private void createProducts() {

        // Hai lô khác hạn để thấy lô gần hết hạn bị trừ trước
        var biscuit = product("Bánh quy bơ", 35000, "Bánh kẹo",
            "Hộp", "12 gói x 25 g");
        batch(biscuit, "BQ-01", 20, 10);
        batch(biscuit, "BQ-02", 180, 40);

        var candy = product("Kẹo dừa", 28000, "Bánh kẹo", "Gói", "400 g");
        batch(candy, "KD-01", 120, 60);

        var chocolate = product("Sô cô la sữa", 45000, "Bánh kẹo",
            "Thanh", "100 g");
        batch(chocolate, "SC-01", 7, 15);

        var tuna = product("Cá ngừ ngâm dầu", 32000, "Đồ hộp", "Lon", "185 g");
        batch(tuna, "CN-01", 400, 50);

        // Còn 2 để thử bán vượt tồn kho
        var pate = product("Pa tê gan", 27000, "Đồ hộp", "Lon", "170 g");
        batch(pate, "PT-01", 200, 2);

        var corn = product("Ngô ngọt đóng hộp", 22000, "Đồ hộp", "Lon", "340 g");
        batch(corn, "NN-01", 300, 30);

        var noodle = product("Mì gói vị tôm", 4500, "Thực phẩm khô",
            "Gói", "75 g");
        batch(noodle, "MG-01", 90, 200);

        // Có một lô đã hết hạn để thử xuất hủy
        var vermicelli = product("Miến dong", 38000, "Thực phẩm khô",
            "Gói", "500 g");
        batch(vermicelli, "MD-02", 240, 25);
        expiredBatch(vermicelli, "MD-01", 5);

        // Hết hàng
        product("Nấm hương khô", 65000, "Thực phẩm khô", "Gói", "100 g");

        // Đã ngừng kinh doanh nhưng kho vẫn còn hàng
        var jelly = product("Thạch trái cây", 30000, "Bánh kẹo", "Túi", "1 kg");
        batch(jelly, "TC-01", 60, 8);
        productService.discontinue(jelly);
    }

    // Mã SP001, SP002... được tự cấp theo thứ tự tạo
    private String product(
            String name, long price, String category,
            String saleUnit, String packaging) {

        return productService.createProduct(
                name, BigDecimal.valueOf(price), List.of(category),
                saleUnit, packaging)
            .getId().toString();
    }

    private void batch(
            String productId, String code, int daysToExpiry, long quantity) {

        LocalDate today = LocalDate.now();

        batchService.importBatch(
            productId, code, today, today.minusDays(30),
            today.plusDays(daysToExpiry), quantity);
    }

    // importBatch từ chối hàng hết hạn nên lô này lưu thẳng vào kho
    private void expiredBatch(String productId, String code, long quantity) {

        LocalDate today = LocalDate.now();

        batchRepository.save(new Batch(
            productId, code, today.minusDays(100), today.minusDays(200),
            today.minusDays(3), quantity));
    }
}
