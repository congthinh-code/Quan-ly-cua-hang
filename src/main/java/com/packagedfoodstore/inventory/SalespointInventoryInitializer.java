package com.packagedfoodstore.inventory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/**
 * Khi khởi động, đưa các lô hàng có từ trước vào Inventory của Salespoint.
 * Những lần chạy sau không thay đổi gì nếu hai bên đã khớp.
 */
@Component
public class SalespointInventoryInitializer implements CommandLineRunner {

    private static final Logger LOG =
        LoggerFactory.getLogger(SalespointInventoryInitializer.class);

    private final SalespointInventoryService inventoryService;

    public SalespointInventoryInitializer(
            SalespointInventoryService inventoryService) {

        this.inventoryService = inventoryService;
    }

    @Override
    public void run(String... args) {
        LOG.info("Đồng bộ Inventory của Salespoint: {} sản phẩm được cập nhật",
            inventoryService.synchronizeAll());
    }
}
