# Packaged Food Store

Hệ thống quản lý cửa hàng thực phẩm đóng gói: sản phẩm, kho theo lô và hạn sử
dụng, bán hàng. Xây dựng trên Spring Boot 4.1 và Salespoint Framework 11.

## Chạy thử nhanh với dữ liệu mẫu

Chỉ cần JDK 25, không cần SQL Server. Dữ liệu nằm trong tệp H2 ở thư mục
`data/` và còn nguyên sau khi khởi động lại.

**Bằng Eclipse:** Import > Existing Maven Projects, mở Run Configurations của
`PackagedFoodStoreApplication`, thẻ Arguments, ô Program arguments nhập:

```
--spring.profiles.active=demo
```

**Bằng dòng lệnh** (cần Maven 3.9 trở lên), tại thư mục dự án:

```
mvn spring-boot:run -Dspring-boot.run.profiles=demo
```

Mở <http://localhost:8080> và đăng nhập:

| Vai trò | Tên đăng nhập | Mật khẩu |
|---|---|---|
| Quản lý cửa hàng | `quanly` | `quanly123` |
| Nhân viên bán hàng | `nhanvien` | `nhanvien123` |

Đây là tài khoản mẫu, chỉ tồn tại ở chế độ này. Muốn tạo lại dữ liệu từ đầu thì
tắt ứng dụng và xóa thư mục `data/`.

## Chạy với SQL Server

1. Cài JDK 25 và SQL Server 2019 trở lên (cổng 1433).
2. Thiết lập database và biến môi trường theo
   [docs/database-setup.md](docs/database-setup.md).
3. Chạy `PackagedFoodStoreApplication`, không đặt profile.
4. Đăng nhập bằng tài khoản ADMIN đã khai báo, vào **Tài khoản** để tạo nhân viên.

Chế độ này không tạo dữ liệu mẫu. Sản phẩm có từ trước được tự cấp mã
`SP001`, `SP002`... trong bảng `product_sale_info` ở lần chạy đầu. Các lô hàng
có từ trước được cộng vào Inventory của Salespoint, bản thân lô không đổi.

## Quyền của từng vai trò

| Chức năng | Quản lý (`ADMIN`) | Nhân viên (`STAFF`) |
|---|---|---|
| Xem, tìm sản phẩm theo tên hoặc mã | Có | Có |
| Thêm, sửa, ngừng kinh doanh, xóa sản phẩm | Có | Không |
| Nhập kho, xuất kho, xem lô hàng | Có | Không, chỉ thấy số còn bán được |
| Bán hàng, tạo và hủy đơn chờ | Có | Có |
| Xem đơn hàng | Mọi đơn | Đơn do mình lập |
| Tạo, khóa tài khoản nhân viên | Có | Không |

Quyền được kiểm tra ở máy chủ trong `SecurityConfig` và `SalesService`.

## Luồng demo

1. Đăng nhập `nhanvien`, vào **Bán hàng**, tìm `SP001` hoặc `banh quy`.
2. Thêm vào giỏ, đổi số lượng, bấm **Thu tiền mặt và hoàn tất bán hàng**.
3. Xem đơn vừa tạo trong **Đơn hàng**.
4. Thêm 3 hộp Pa tê gan (chỉ còn 2): hệ thống từ chối và không tạo đơn.
5. Đăng nhập `quanly`, vào **Quản lý kho** > Danh sách lô hàng: lô `BQ-01` gần
   hết hạn bị trừ trước `BQ-02`.
6. Nhập thêm hàng, ngừng kinh doanh một sản phẩm, tạo tài khoản nhân viên.

## Kiểm thử

Test dùng H2 trong bộ nhớ, không kết nối SQL Server. Trong Eclipse: chuột phải
vào project > Run As > JUnit Test. Bằng dòng lệnh: `mvn test`.

## Phần dùng của Salespoint và phần tự viết

| Module | Dùng của Salespoint | Tự viết và lý do |
|---|---|---|
| Sản phẩm | `Product`, `Catalog` | `ProductSaleInfo`, `ProductPackaging`: mã ngắn, trạng thái kinh doanh và quy cách mà `Product` không có |
| Kho | `UniqueInventory`, `UniqueInventoryItem`: tổng tồn kho của từng sản phẩm | `Batch` và phiếu xuất: Salespoint không quản lý lô, hạn sử dụng và FEFO. `SalespointInventoryService` cập nhật tổng trong cùng giao dịch với lô. Cơ chế tự trừ kho theo đơn của Salespoint được tắt (`salespoint.inventory.disable-updates=true`) vì không chọn lô được, và cộng nhầm hàng vào kho khi hủy đơn chưa thanh toán |
| Bán hàng | `Cart`, `Order`, `OrderManagement`, `Cash` | Kiểm tra giá, trạng thái và tồn kho theo lô, định dạng tiền VND |
| Tài khoản | `UserAccountManagement`, `Role` | `AccountService`: trang tạo và khóa nhân viên |

Hướng dẫn cho module khác: [docs/product-lookup.md](docs/product-lookup.md).
