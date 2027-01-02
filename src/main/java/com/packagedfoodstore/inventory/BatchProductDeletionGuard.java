package com.packagedfoodstore.inventory;

import java.util.Optional;

import org.salespointframework.catalog.Product;
import org.springframework.stereotype.Component;

import com.packagedfoodstore.product.ProductDeletionGuard;

/**
 * Không cho xóa sản phẩm khi vẫn còn hàng trong lô, kể cả lô đã hết hạn.
 * Lô đã xuất hết thì không cản việc ngừng kinh doanh sản phẩm.
 */
@Component
public class BatchProductDeletionGuard implements ProductDeletionGuard {

    private final BatchRepository batchRepository;
    private final SalespointInventoryService inventoryService;

    public BatchProductDeletionGuard(
            BatchRepository batchRepository,
            SalespointInventoryService inventoryService) {

        this.batchRepository = batchRepository;
        this.inventoryService = inventoryService;
    }

    @Override
    public Optional<String> reasonNotToDelete(Product product) {

        long remaining = batchRepository
            .findByProductId(product.getId().toString())
            .stream()
            .mapToLong(Batch::getRemainingQuantity)
            .sum();

        if (remaining == 0) {
            return inventoryService.hasStock(product)
                ? Optional.of(
                    "Không thể xóa sản phẩm vì vẫn còn dữ liệu tồn kho")
                : Optional.empty();
        }

        return Optional.of("Không thể xóa sản phẩm vì trong kho vẫn còn "
                + remaining + " sản phẩm");
    }

    /** Kho đã hết hàng, chỉ còn dòng tổng bằng 0 trong Inventory. */
    @Override
    public void beforeDelete(Product product) {
        inventoryService.removeEmptyItem(product);
    }
}
