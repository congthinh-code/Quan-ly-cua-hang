package com.packagedfoodstore.sales;

import java.util.Map;

import org.springframework.stereotype.Component;

import com.packagedfoodstore.inventory.OrderCodeProvider;

/** Cung cấp mã đơn hàng dễ đọc cho các trang kho. */
@Component
public class SalesOrderCodeProvider implements OrderCodeProvider {

    private final SalesService salesService;

    public SalesOrderCodeProvider(SalesService salesService) {
        this.salesService = salesService;
    }

    @Override
    public Map<String, String> findOrderCodes() {
        return salesService.findOrderCodes();
    }
}
