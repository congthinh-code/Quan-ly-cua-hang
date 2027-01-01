# Thiết lập database

## Máy mới, chưa có PackagedFoodStoreDB

1. Cần SQL Server 2019 trở lên, cổng 1433.
2. Mở `db/create-database.sql` trong SSMS và chạy một lần.
3. Kết quả phải có collation `Vietnamese_100_CI_AS_SC_UTF8`.
4. Khai báo biến môi trường trong Eclipse, mục
   Run Configurations > Environment:
   - `DB_USERNAME`
   - `DB_PASSWORD`
   - `APP_ADMIN_USERNAME` (không bắt buộc, mặc định là `admin`)
   - `APP_ADMIN_PASSWORD`
5. Chạy ứng dụng. Hibernate tự tạo các bảng.

Không ghi mật khẩu vào mã nguồn và không đưa lên Git.

## Vì sao cần collation UTF-8

Salespoint và Hibernate tạo cột chữ kiểu `varchar`. Với collation mặc định
của SQL Server, `varchar` làm mất dấu tiếng Việt. Collation UTF-8 giúp
`varchar` lưu đủ tiếng Việt mà không cần đổi mã nguồn.

Giới hạn: `varchar(255)` khi đó tính theo byte, mỗi chữ có dấu chiếm 2 đến
3 byte. Tên sản phẩm được giới hạn 100 ký tự nên tên thông thường luôn vừa.

## Máy đã có PackagedFoodStoreDB

Script không thay đổi database đã tồn tại. Database cũ đã được sửa tay hai cột
thành `NVARCHAR(255)`: `product.name` và `product_categories.categories`.

- Không xóa hoặc tạo lại database này khi chưa có sự đồng ý của nhóm.
- Các cột chữ khác, ví dụ `order_line.product_name` và họ tên trong
  `user_account`, có thể vẫn là `varchar`. Cần kiểm tra trước khi làm Sales.

Lệnh kiểm tra, chỉ đọc:

```sql
SELECT TABLE_NAME, COLUMN_NAME, DATA_TYPE, COLLATION_NAME
FROM INFORMATION_SCHEMA.COLUMNS
WHERE DATA_TYPE IN ('varchar', 'nvarchar')
ORDER BY TABLE_NAME, COLUMN_NAME;
```

## Không bật use_nationalized_character_data

Không thêm `hibernate.use_nationalized_character_data=true`. Trên database đã
sửa tay, cấu hình này làm ứng dụng không khởi động được:
`The conversion from varchar to NCHAR is unsupported`.