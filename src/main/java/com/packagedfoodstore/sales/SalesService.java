package com.packagedfoodstore.sales;

import java.util.List;
import java.util.Comparator;
import java.util.Map;
import java.util.TreeMap;

import javax.money.MonetaryAmount;

import org.javamoney.moneta.Money;

import org.salespointframework.order.Cart;
import org.salespointframework.order.CartItem;
import org.salespointframework.order.Order;
import org.salespointframework.order.Order.OrderIdentifier;
import org.salespointframework.order.OrderManagement;
import org.salespointframework.payment.Cash;
import org.salespointframework.useraccount.UserAccountManagement;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.packagedfoodstore.product.ProductService;
import com.packagedfoodstore.inventory.BatchService;

@Service
public class SalesService {

    private final Cart cart;
    private final ProductService productService;
    private final BatchService batchService;
    private final OrderManagement<Order> orderManagement;
    private final UserAccountManagement userAccountManagement;
    private final SalesMoneyFormatter moneyFormatter;

    public SalesService(
            Cart cart,
            ProductService productService,
            BatchService batchService,
            OrderManagement<Order> orderManagement,
            UserAccountManagement userAccountManagement,
            SalesMoneyFormatter moneyFormatter) {

        this.cart = cart;
        this.productService = productService;
        this.batchService = batchService;
        this.orderManagement = orderManagement;
        this.userAccountManagement = userAccountManagement;
        this.moneyFormatter = moneyFormatter;
    }

    // Thêm sản phẩm vào giỏ hàng
    public void addItem(String productId, long quantity) {

        if (quantity <= 0) {
            throw new IllegalArgumentException(
                "Số lượng phải lớn hơn 0.");
        }

        var product = productService.getById(productId);

        cart.addOrUpdateItem(product, quantity);
    }

    // Lấy danh sách sản phẩm trong giỏ hàng
    public List<CartItem> getItems() {

        return cart.stream().toList();
    }

    // Xóa một sản phẩm khỏi giỏ hàng
    public void removeItem(String cartItemId) {

        cart.removeItem(cartItemId);
    }

    // Xóa toàn bộ giỏ hàng
    public void clearCart() {

        cart.clear();
    }

    // Lấy giỏ hàng
    public Cart getCart() {

        return cart;
    }

    // Kiểm tra giỏ hàng trống
    public boolean isEmpty() {

        return cart.isEmpty();
    }

    // Lấy tổng số lượng sản phẩm
    public int getNumberOfItems() {

        return cart.getNumberOfItems();
    }

    // Chuẩn hóa tiền tệ cho đơn hàng
    private void normalizeOrderCurrency(Order order) {

        if (!order.isOpen()) {
            throw new IllegalStateException(
                "Chỉ được cập nhật đơn hàng chưa thanh toán.");
        }

        if (order.getOrderLines().stream().findAny().isEmpty()) {
            throw new IllegalStateException(
                "Đơn hàng không có sản phẩm.");
        }

        // Kiểm tra tiền tệ của sản phẩm và phụ phí
        calculateOrderTotal(order);

        // Nếu chưa có phụ phí, bổ sung 0 VND
        // để tránh Salespoint mặc định sử dụng 0 EUR
        if (order.getAllChargeLines()
                .stream().findAny().isEmpty()) {

            order.addChargeLine(
                Money.of(0, "VND"),
                "Phụ phí mặc định (VND)"
            );
        }

        // Kiểm tra hàm tính tổng gốc của Salespoint
        order.getTotal();
    }

    // Tạo đơn hàng bằng Salespoint
    @Transactional
    public Order createOrder(String username) {

        if (cart.isEmpty()) {
            throw new IllegalStateException(
                "Giỏ hàng đang trống.");
        }

        var userAccount = userAccountManagement
            .findByUsername(username)
            .orElseThrow(() -> new IllegalStateException(
                "Không tìm thấy tài khoản người dùng."));

        Order order = new Order(
            userAccount.getId(),
            Cash.CASH
        );

        cart.addItemsTo(order);

        // Chuẩn hóa tiền tệ trước khi lưu
        normalizeOrderCurrency(order);

        return orderManagement.save(order);
    }

    // Tính tổng tiền đơn hàng bằng VND
    private MonetaryAmount calculateOrderTotal(Order order) {

        MonetaryAmount total = Money.of(0, "VND");

        // Tổng tiền sản phẩm
        for (var line : order.getOrderLines()) {

            total = total.add(line.getPrice());
        }

        // Tổng các khoản phụ phí
        for (var charge : order.getAllChargeLines()) {

            total = total.add(charge.getPrice());
        }

        return total;
    }

    // Tìm đơn hàng và kiểm tra quyền sở hữu
    private Order getOwnedOrder(
            String orderId,
            String username) {

        var userAccount = userAccountManagement
            .findByUsername(username)
            .orElseThrow(() -> new IllegalStateException(
                "Không tìm thấy tài khoản người dùng."));

        Order order = orderManagement
            .get(OrderIdentifier.of(orderId))
            .orElseThrow(() -> new IllegalArgumentException(
                "Không tìm thấy đơn hàng."));

        if (!order.getUserAccountIdentifier()
                .equals(userAccount.getId())) {

            throw new IllegalArgumentException(
                "Không có quyền truy cập đơn hàng này.");
        }

        return order;
    }

    // Lấy lịch sử đơn hàng
    @Transactional(readOnly = true)
    public List<OrderHistoryDto> getOrderHistory(
            String username) {

        var userAccount = userAccountManagement
            .findByUsername(username)
            .orElseThrow(() -> new IllegalStateException(
                "Không tìm thấy tài khoản người dùng."));

        return orderManagement.findBy(userAccount)
            .stream()
            .sorted(
                Comparator.comparing(Order::getDateCreated)
                    .reversed()
            )
            .map(order -> new OrderHistoryDto(

                // Mã đơn hàng
                order.getId().toString(),

                // Ngày tạo đơn hàng
                order.getDateCreated(),

                // Tổng tiền đã định dạng
                moneyFormatter.format(
                    calculateOrderTotal(order)
                ),

                // Trạng thái đơn hàng
                order.getOrderStatus()

            ))
            .toList();
    }

    // Lấy chi tiết đơn hàng
    @Transactional(readOnly = true)
    public OrderDetailDto getOrderDetail(
            String orderId,
            String username) {

        Order order = getOwnedOrder(orderId, username);

        List<OrderLineDto> items = order.getOrderLines()
            .stream()
            .map(line -> new OrderLineDto(

                // Mã sản phẩm
                line.getProductIdentifier().toString(),

                // Tên sản phẩm
                line.getProductName(),

                // Đơn giá tại thời điểm tạo đơn hàng
                // và định dạng theo tiền Việt Nam
                moneyFormatter.format(
                    line.getPrice()
                        .divide(line.getQuantity().getAmount())
                ),

                // Số lượng sản phẩm
                line.getQuantity().toString(),

                // Thành tiền đã định dạng
                moneyFormatter.format(
                    line.getPrice()
                )

            ))
            .toList();

        String paymentMethod = Cash.CASH.equals(
            order.getPaymentMethod()
        ) ? "Tiền mặt" : "Khác";

        return new OrderDetailDto(

            // Mã đơn hàng
            order.getId().toString(),

            // Ngày tạo
            order.getDateCreated(),

            // Tổng tiền đã định dạng
            moneyFormatter.format(
                calculateOrderTotal(order)
            ),

            // Trạng thái
            order.getOrderStatus(),

            // Phương thức thanh toán
            paymentMethod,

            // Danh sách sản phẩm
            items
        );
    }

    // Xác nhận đã nhận thanh toán tiền mặt
    @Transactional
    public void payOrder(
            String orderId,
            String username) {

        Order order = getOwnedOrder(orderId, username);

        // Chỉ thanh toán đơn hàng OPEN
        if (!order.isOpen()) {

            throw new IllegalStateException(
                "Đơn hàng không ở trạng thái chờ thanh toán.");
        }

        // Kiểm tra phương thức thanh toán
        if (!Cash.CASH.equals(order.getPaymentMethod())) {

            throw new IllegalStateException(
                "Chỉ hỗ trợ thanh toán bằng tiền mặt.");
        }

        // Xử lý cả đơn hàng cũ chưa có phụ phí VND
        normalizeOrderCurrency(order);

        // Thanh toán bằng API của Salespoint
        boolean paid = orderManagement.payOrder(order);

        if (!paid) {

            throw new IllegalStateException(
                "Thanh toán đơn hàng không thành công.");
        }
    }

    // Hoàn tất đơn hàng và tự động xuất kho theo FEFO
    @Transactional
    public void completeOrder(
            String orderId,
            String username) {

        // Tìm đơn hàng và kiểm tra quyền sở hữu
        Order order = getOwnedOrder(orderId, username);

        // Kiểm tra đơn hàng đã hoàn tất chưa
        if (order.isCompleted()) {

            throw new IllegalStateException(
                "Đơn hàng đã được hoàn tất trước đó.");
        }

        // Chỉ hoàn tất đơn hàng đã thanh toán
        if (!order.isPaid()) {

            throw new IllegalStateException(
                "Chỉ được hoàn tất đơn hàng đã thanh toán.");
        }

        // Gom số lượng sản phẩm trong đơn hàng
        Map<String, Long> requestedQuantities =
            new TreeMap<>();

        for (var line : order.getOrderLines()) {

            String productId =
                line.getProductIdentifier().toString();

            long quantity = line.getQuantity()
                .getAmount()
                .longValueExact();

            if (quantity <= 0) {

                throw new IllegalStateException(
                    "Số lượng sản phẩm trong đơn hàng không hợp lệ.");
            }

            requestedQuantities.merge(
                productId,
                quantity,
                Math::addExact
            );
        }

        // Xuất kho tự động theo FEFO
        // Tạo một phiếu xuất ORDER cho toàn bộ đơn hàng
        batchService.issueOrderStock(
            order.getId().toString(),
            requestedQuantities
        );

        // Hoàn tất đơn hàng bằng Salespoint
        orderManagement.completeOrder(order);
    }

    // Cập nhật số lượng sản phẩm trong giỏ hàng
    public void updateQuantity(
            String cartItemId,
            long quantity) {

        // Kiểm tra số lượng mới
        if (quantity <= 0) {

            throw new IllegalArgumentException(
                "Số lượng phải lớn hơn 0."
            );
        }

        // Tìm sản phẩm trong giỏ hàng
        CartItem item = cart.getItem(cartItemId)
            .orElseThrow(() -> new IllegalArgumentException(
                "Không tìm thấy sản phẩm trong giỏ hàng."
            ));

        // Lấy số lượng hiện tại
        long currentQuantity = item.getQuantity()
            .getAmount()
            .longValueExact();

        // Tính số lượng chênh lệch
        long difference = quantity - currentQuantity;

        // Không cập nhật nếu số lượng không thay đổi
        if (difference == 0) {

            return;
        }

        // Sử dụng Cart có sẵn của Salespoint
        cart.addOrUpdateItem(
            item.getProduct(),
            difference
        );
    }
}
