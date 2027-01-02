package com.packagedfoodstore.sales;

import java.util.ArrayList;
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
import org.salespointframework.order.OrderStatus;
import org.salespointframework.payment.Cash;
import org.salespointframework.useraccount.UserAccount;
import org.salespointframework.useraccount.UserAccountManagement;

import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.packagedfoodstore.common.InvalidInputException;
import com.packagedfoodstore.product.ProductService;
import com.packagedfoodstore.inventory.BatchService;

import jakarta.persistence.EntityManager;

/**
 * Nghiệp vụ bán hàng: giỏ hàng, tạo đơn, thanh toán, hoàn tất và hủy đơn.
 *
 * <p>Giỏ hàng và vòng đời đơn dùng {@code Cart}, {@code Order} và
 * {@code OrderManagement} của Salespoint. Lớp này bổ sung các kiểm tra của
 * cửa hàng (giá, trạng thái kinh doanh, tồn kho theo lô) và gọi
 * {@code BatchService} để xuất kho.
 */
@Service
public class SalesService {

    private final Cart cart;
    private final ProductService productService;
    private final BatchService batchService;
    private final OrderManagement<Order> orderManagement;
    private final UserAccountManagement userAccountManagement;
    private final SalesMoneyFormatter moneyFormatter;
    private final EntityManager entityManager;

    public SalesService(
            Cart cart,
            ProductService productService,
            BatchService batchService,
            OrderManagement<Order> orderManagement,
            UserAccountManagement userAccountManagement,
            SalesMoneyFormatter moneyFormatter,
            EntityManager entityManager) {

        this.cart = cart;
        this.productService = productService;
        this.batchService = batchService;
        this.orderManagement = orderManagement;
        this.userAccountManagement = userAccountManagement;
        this.moneyFormatter = moneyFormatter;
        this.entityManager = entityManager;
    }

    /**
     * Thêm sản phẩm vào giỏ hàng.
     *
     * @param productId ID sản phẩm
     * @param quantity số lượng, lớn hơn 0
     * @throws IllegalArgumentException khi số lượng sai hoặc sản phẩm đã ngừng
     *         kinh doanh
     */
    public void addItem(String productId, long quantity) {

        if (quantity <= 0) {
            throw new IllegalArgumentException(
                "Số lượng phải lớn hơn 0.");
        }

        var product = productService.getById(productId);

        if (!productService.isActive(productId)) {
            throw new IllegalArgumentException(
                "Sản phẩm đã ngừng kinh doanh: " + product.getName());
        }

        cart.addOrUpdateItem(product, quantity);
    }

    /** Lấy danh sách sản phẩm trong giỏ hàng. */
    public List<CartItem> getItems() {

        return cart.stream().toList();
    }

    /** Xóa một sản phẩm khỏi giỏ hàng. */
    public void removeItem(String cartItemId) {

        cart.removeItem(cartItemId);
    }

    /** Xóa toàn bộ giỏ hàng. */
    public void clearCart() {

        cart.clear();
    }

    /** Lấy giỏ hàng. */
    public Cart getCart() {

        return cart;
    }

    /** Kiểm tra giỏ hàng trống. */
    public boolean isEmpty() {

        return cart.isEmpty();
    }

    /** Lấy tổng số lượng sản phẩm. */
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

    // Số lượng từng sản phẩm trong đơn, gộp các dòng cùng sản phẩm.
    // TreeMap giữ thứ tự cố định để các giao dịch khóa lô theo cùng thứ tự.
    private static Map<String, Long> quantitiesOf(Order order) {

        Map<String, Long> quantities = new TreeMap<>();

        for (var line : order.getOrderLines()) {

            long quantity = line.getQuantity()
                .getAmount()
                .longValueExact();

            if (quantity <= 0) {

                throw new IllegalStateException(
                    "Số lượng sản phẩm trong đơn hàng không hợp lệ.");
            }

            quantities.merge(
                line.getProductIdentifier().toString(),
                quantity,
                Math::addExact
            );
        }

        return quantities;
    }

    // Số lượng đã thu tiền nhưng chưa xuất kho, phải để dành cho các đơn đó
    private Map<String, Long> reservedQuantities() {

        Map<String, Long> reserved = new TreeMap<>();

        orderManagement.findBy(OrderStatus.PAID)
            .forEach(order -> quantitiesOf(order).forEach(
                (productId, quantity) ->
                    reserved.merge(productId, quantity, Math::addExact)));

        return reserved;
    }

    /**
     * Số lượng còn bán được của từng sản phẩm, để hiển thị trên trang bán hàng.
     */
    @Transactional(readOnly = true)
    public Map<String, Long> getSellableQuantities() {

        Map<String, Long> reserved = reservedQuantities();
        Map<String, Long> sellable =
            new TreeMap<>(batchService.getAvailableQuantities());

        sellable.replaceAll((productId, available) ->
            Math.max(0, available - reserved.getOrDefault(productId, 0L)));

        return sellable;
    }

    // Kiểm tra tồn kho cho đơn chưa thanh toán. Các lô bị khóa đến hết giao
    // dịch, nên hai đơn không thể cùng nhận tiền cho một món hàng cuối cùng.
    private void requireStock(Order order) {

        Map<String, Long> needed = quantitiesOf(order);
        Map<String, Long> available = new TreeMap<>();

        needed.keySet().forEach(productId -> available.put(
            productId, batchService.lockAvailableQuantity(productId)));

        // Đọc sau khi đã khóa lô để thấy đơn vừa thanh toán xong
        Map<String, Long> reserved = reservedQuantities();

        needed.forEach((productId, quantity) -> {

            long sellable = Math.max(0, available.get(productId)
                - reserved.getOrDefault(productId, 0L));

            if (sellable < quantity) {

                throw new InvalidInputException(
                    "Không đủ hàng: "
                        + productService.getById(productId).getName()
                        + " còn " + sellable
                        + ", đơn hàng cần " + quantity + ".");
            }
        });
    }

    // So giỏ hàng với dữ liệu hiện tại của cửa hàng. Giỏ giữ bản sao sản phẩm
    // từ lúc thêm vào, nên giá có thể đã cũ. Giỏ được sửa cho đúng, rồi báo để
    // nhân viên xem lại thay vì tự ý bán với giá khác giá đang hiển thị.
    private void refreshCart() {

        List<String> changes = new ArrayList<>();

        for (CartItem item : getItems()) {

            var productId = item.getProduct().getId().toString();
            var current = productService.findById(productId);

            if (current.isEmpty() || !productService.isActive(productId)) {

                cart.removeItem(item.getId());
                changes.add(item.getProductName()
                    + " đã ngừng kinh doanh và được bỏ khỏi giỏ hàng");
                continue;
            }

            var oldPrice = item.getProduct().getPrice();
            var newPrice = current.get().getPrice();

            if (!oldPrice.isEqualTo(newPrice)) {

                cart.removeItem(item.getId());
                cart.addOrUpdateItem(current.get(), item.getQuantity());
                changes.add("giá " + item.getProductName() + " đổi từ "
                    + moneyFormatter.format(oldPrice) + " thành "
                    + moneyFormatter.format(newPrice));
            }
        }

        if (!changes.isEmpty()) {
            throw new IllegalStateException(String.join("; ", changes)
                + ". Vui lòng kiểm tra lại giỏ hàng.");
        }
    }

    // Không thu tiền đơn chờ có sản phẩm vừa ngừng kinh doanh
    private void requireActiveProducts(Order order) {

        for (var line : order.getOrderLines()) {

            if (!productService.isActive(
                    line.getProductIdentifier().toString())) {

                throw new IllegalStateException(
                    "Sản phẩm đã ngừng kinh doanh: " + line.getProductName()
                        + ". Vui lòng hủy đơn hàng này.");
            }
        }
    }

    // Tài khoản đang thao tác. Người vừa bị khóa không bán tiếp được,
    // kể cả khi phiên đăng nhập cũ vẫn còn
    private UserAccount requireAccount(String username) {

        var account = userAccountManagement
            .findByUsername(username)
            .orElseThrow(() -> new IllegalStateException(
                "Không tìm thấy tài khoản người dùng."));

        if (!account.isEnabled()) {
            throw new AccessDeniedException("Tài khoản đã bị khóa.");
        }

        return account;
    }

    /**
     * Bán hàng trong một bước: tạo đơn, thu tiền mặt mô phỏng, trừ kho và
     * hoàn tất. Tất cả nằm trong một giao dịch, có lỗi thì hoàn tác toàn bộ
     * nên không có đơn dở dang và kho không bị trừ.
     *
     * @param username tên đăng nhập của người bán
     * @return đơn hàng đã hoàn tất
     * @throws IllegalStateException khi giỏ trống, giá đã đổi hoặc có sản phẩm
     *         ngừng kinh doanh
     * @throws InvalidInputException khi không đủ hàng
     */
    @Transactional
    public Order sell(String username) {

        Order order = createOrder(username);

        // createOrder đã kiểm tra và khóa các lô hàng của đơn này
        pay(order);
        complete(order);

        return order;
    }

    /**
     * Tạo đơn hàng bằng Salespoint.
     *
     * @param username tên đăng nhập của người lập đơn
     * @return đơn hàng chờ thanh toán
     * @throws IllegalStateException khi giỏ trống, giá đã đổi hoặc có sản phẩm
     *         ngừng kinh doanh
     * @throws InvalidInputException khi không đủ hàng
     */
    @Transactional
    public Order createOrder(String username) {

        if (cart.isEmpty()) {
            throw new IllegalStateException(
                "Giỏ hàng đang trống.");
        }

        var userAccount = requireAccount(username);

        refreshCart();

        Order order = new Order(
            userAccount.getId(),
            Cash.CASH
        );

        cart.addItemsTo(order);

        // Chuẩn hóa tiền tệ trước khi lưu
        normalizeOrderCurrency(order);

        requireStock(order);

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

    // Tìm đơn hàng. ADMIN xem được mọi đơn, người khác chỉ xem đơn của mình
    private Order getAccessibleOrder(
            String orderId,
            String username,
            boolean admin) {

        var userAccount = requireAccount(username);

        Order order = orderManagement
            .get(OrderIdentifier.of(orderId))
            .orElseThrow(() -> new IllegalArgumentException(
                "Không tìm thấy đơn hàng."));

        if (!admin && !order.getUserAccountIdentifier()
                .equals(userAccount.getId())) {

            throw new IllegalArgumentException(
                "Không có quyền truy cập đơn hàng này.");
        }

        return order;
    }

    /**
     * Mã dễ đọc DH-001, DH-002... theo thứ tự tạo đơn, tra theo ID đơn hàng.
     * Đánh số trên mọi đơn để quản lý và nhân viên thấy cùng một mã.
     */
    @Transactional(readOnly = true)
    public Map<String, String> findOrderCodes() {

        List<Order> orders = orderManagement.findAll(Pageable.unpaged())
            .stream()
            .sorted(Comparator.comparing(Order::getDateCreated)
                .thenComparing(order -> order.getId().toString()))
            .toList();

        Map<String, String> codes = new TreeMap<>();

        for (Order order : orders) {
            codes.put(order.getId().toString(),
                String.format("DH-%03d", codes.size() + 1));
        }

        return codes;
    }

    // Tên đăng nhập của người đặt hàng
    private String customerOf(Order order) {

        return userAccountManagement
            .get(order.getUserAccountIdentifier())
            .map(account -> account.getUsername())
            .orElse("Không rõ");
    }

    /**
     * Lấy lịch sử đơn hàng. ADMIN thấy đơn của mọi tài khoản.
     *
     * @param username tên đăng nhập của người xem
     * @param admin {@code true} nếu là quản lý
     * @return các đơn được phép xem, mới nhất trước
     */
    @Transactional(readOnly = true)
    public List<OrderHistoryDto> getOrderHistory(
            String username,
            boolean admin) {

        var userAccount = requireAccount(username);

        var orders = admin
            ? orderManagement.findAll(Pageable.unpaged())
            : orderManagement.findBy(userAccount);

        Map<String, String> orderCodes = findOrderCodes();

        return orders
            .stream()
            .sorted(
                Comparator.comparing(Order::getDateCreated)
                    .reversed()
            )
            .map(order -> new OrderHistoryDto(

                // Mã đơn hàng
                order.getId().toString(),
                orderCodes.get(order.getId().toString()),

                // Người đặt hàng
                customerOf(order),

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

    /**
     * Lấy chi tiết đơn hàng.
     *
     * @param orderId mã đơn hàng
     * @param username tên đăng nhập của người thao tác
     * @param admin {@code true} nếu là quản lý, được thao tác trên mọi đơn
     * @return thông tin đơn hàng
     * @throws IllegalArgumentException khi không có đơn hoặc không có quyền
     */
    @Transactional(readOnly = true)
    public OrderDetailDto getOrderDetail(
            String orderId,
            String username,
            boolean admin) {

        Order order = getAccessibleOrder(orderId, username, admin);
        Map<String, String> codes = productService.findCodes();

        List<OrderLineDto> items = order.getOrderLines()
            .stream()
            .map(line -> new OrderLineDto(

                // Mã sản phẩm, dùng ID nếu sản phẩm cũ đã bị xóa
                codes.getOrDefault(
                    line.getProductIdentifier().toString(),
                    line.getProductIdentifier().toString()),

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
            findOrderCodes().get(order.getId().toString()),

            // Người đặt hàng
            customerOf(order),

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

    /**
     * Xác nhận đã nhận thanh toán tiền mặt.
     *
     * @param orderId mã đơn hàng
     * @param username tên đăng nhập của người thao tác
     * @param admin {@code true} nếu là quản lý, được thao tác trên mọi đơn
     * @throws IllegalArgumentException khi không có đơn hoặc không có quyền
     * @throws IllegalStateException khi đơn không ở trạng thái chờ thanh toán
     * @throws InvalidInputException khi không đủ hàng
     */
    @Transactional
    public void payOrder(
            String orderId,
            String username,
            boolean admin) {

        Order order = getAccessibleOrder(orderId, username, admin);

        // Kiểm tra tồn kho trước khi nhận tiền
        if (order.isOpen()) {

            requireActiveProducts(order);
            requireStock(order);

            // Đọc lại đơn sau khi khóa lô, phòng khi bấm thanh toán hai lần
            entityManager.refresh(order);
        }

        pay(order);
    }

    private void pay(Order order) {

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

    /**
     * Hủy đơn hàng chưa thanh toán. Đơn này chưa trừ kho nên không cần hoàn
     * hàng. Đơn đã thu tiền thì không hủy được: Salespoint 11 ghi bút toán
     * hoàn tiền bằng EUR nên báo lỗi với đơn hàng VND.
     *
     * @param orderId mã đơn hàng
     * @param username tên đăng nhập của người thao tác
     * @param admin {@code true} nếu là quản lý, được thao tác trên mọi đơn
     * @throws IllegalArgumentException khi không có đơn hoặc không có quyền
     * @throws IllegalStateException khi đơn đã thanh toán
     */
    @Transactional
    public void cancelOrder(
            String orderId,
            String username,
            boolean admin) {

        Order order = getAccessibleOrder(orderId, username, admin);

        if (!order.isOpen()) {

            throw new IllegalStateException(
                "Chỉ được hủy đơn hàng chưa thanh toán.");
        }

        orderManagement.cancelOrder(order, "Hủy bởi " + username);
    }

    /**
     * Hoàn tất đơn hàng và tự động xuất kho theo FEFO.
     *
     * @param orderId mã đơn hàng
     * @param username tên đăng nhập của người thao tác
     * @param admin {@code true} nếu là quản lý, được thao tác trên mọi đơn
     * @throws IllegalArgumentException khi không có đơn hoặc không có quyền
     * @throws IllegalStateException khi đơn chưa thanh toán hoặc đã hoàn tất
     * @throws InvalidInputException khi không đủ hàng để xuất
     */
    @Transactional
    public void completeOrder(
            String orderId,
            String username,
            boolean admin) {

        // Tìm đơn hàng và kiểm tra quyền sở hữu
        Order order = getAccessibleOrder(orderId, username, admin);

        complete(order);
    }

    private void complete(Order order) {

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

        // Xuất kho tự động theo FEFO
        // Tạo một phiếu xuất ORDER cho toàn bộ đơn hàng
        batchService.issueOrderStock(
            order.getId().toString(),
            quantitiesOf(order)
        );

        // Hoàn tất đơn hàng bằng Salespoint
        orderManagement.completeOrder(order);
    }

    /**
     * Cập nhật số lượng sản phẩm trong giỏ hàng.
     *
     * @param cartItemId ID dòng trong giỏ
     * @param quantity số lượng mới, lớn hơn 0
     * @throws IllegalArgumentException khi số lượng sai hoặc không có dòng này
     */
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
