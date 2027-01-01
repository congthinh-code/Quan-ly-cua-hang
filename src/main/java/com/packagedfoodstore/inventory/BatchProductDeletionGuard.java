package com.packagedfoodstore.inventory;

import java.util.Optional;

import org.salespointframework.catalog.Product;
import org.springframework.stereotype.Component;

import com.packagedfoodstore.product.ProductDeletionGuard;

// Không cho xóa sản phẩm khi vẫn còn hàng trong lô, kể cả lô đã hết hạn.
// Lô đã xuất hết thì không cản việc ngừng kinh doanh sản phẩm.
@Component
public class BatchProductDeletionGuard implements ProductDeletionGuard {

    private final BatchRepository batchRepository;

    public BatchProductDeletionGuard(BatchRepository batchRepository) {
        this.batchRepository = batchRepository;
    }

    @Override
    public Optional<String> reasonNotToDelete(Product product) {

        long remaining = batchRepository
            .findByProductId(product.getId().toString())
            .stream()
            .mapToLong(Batch::getRemainingQuantity)
            .sum();

        return remaining == 0
            ? Optional.empty()
            : Optional.of("Không thể xóa sản phẩm vì trong kho vẫn còn "
                + remaining + " sản phẩm");
    }
}
