# GreenFlow – Hệ thống quản trị bán hàng

GreenFlow là ứng dụng quản lý bán hàng gồm giao diện web, bốn dịch vụ Java độc lập và các cơ sở dữ liệu SQL Server tương ứng. Hệ thống hỗ trợ quản lý sản phẩm, tồn kho, đơn hàng, xác thực JWT và báo cáo doanh thu/lợi nhuận. Reporting Service duy trì read model riêng trong `ReportingDB`, nhận sự kiện nghiệp vụ qua RabbitMQ và không truy cập trực tiếp `OrderDB` hoặc `ProductDB`.

## Thành phần và cổng dịch vụ

| Thành phần | Cổng | Cơ sở dữ liệu | Chức năng |
|---|---:|---|---|
| Giao diện web | 3000 | — | Đăng nhập và điều hướng các phân hệ |
| Auth Service | 9001 | `AuthDB` | Đăng nhập, phát hành và xác thực JWT |
| Product Service | 9002 | `ProductDB` | CRUD sản phẩm và điều chỉnh tồn kho |
| Order Service | 9003 | `OrderDB` | Tạo, tìm kiếm, cập nhật và hủy đơn hàng |
| Reporting Service | 9004 | `ReportingDB` | Dashboard, báo cáo đơn hàng, sản phẩm, doanh thu, lợi nhuận và tồn kho |
| RabbitMQ | 5672 | — | Chuyển sự kiện bất đồng bộ từ Order/Product sang Reporting |

Order và Product ghi sự kiện vào transactional outbox trong cùng giao dịch cập nhật dữ liệu nghiệp vụ. Publisher chuyển sự kiện đã commit sang RabbitMQ; Reporting Service xử lý theo kiểu at-least-once, chống áp dụng trùng bằng `EventID`, rồi chỉ cập nhật `ReportingDB`. Vì vậy báo cáo nhất quán cuối cùng và có thể trễ vài giây; Reporting Service không cần quyền đọc `OrderDB`/`ProductDB`.

## Yêu cầu

- Windows với PowerShell hoặc Command Prompt.
- JDK 11 trở lên; dự án đã được kiểm tra bằng JDK 25.
- sbt 1.13.x (các dịch vụ hiện dùng 1.13.0 hoặc 1.13.1).
- Node.js 14 trở lên và npm.
- RabbitMQ 4.4.x và Erlang/OTP 28.x tương thích, RabbitMQ lắng nghe tại `localhost:5672`.
- SQL Server đang chạy, cho phép kết nối TCP/IP (mặc định `localhost:1433`).

## Cài đặt lần đầu

### 1. Tạo và nạp cơ sở dữ liệu

Mở từng script trong SQL Server Management Studio và chạy **một lần trên cơ sở dữ liệu mới**, theo thứ tự:

1. `docs/db/AuthDB.sql`
2. `docs/db/ProductDB.sql`
3. `docs/db/OrderDB.sql`
4. `docs/db/ReportingDB.sql`

Các script tạo `AuthDB`, `ProductDB` và `OrderDB` có dữ liệu mẫu; `ReportingDB.sql` chỉ tạo schema projection trống. Không chạy lại các script tạo database trên cơ sở dữ liệu đã có dữ liệu vì một số lệnh seed không dành cho việc chạy lặp.

Nếu dùng cơ sở dữ liệu cũ, chỉ chạy migration tương ứng khi cột còn thiếu:

- `docs/db/add-order-customer-details.sql` — bổ sung email/địa chỉ khách hàng cho `OrderDB`.
- `docs/db/add-cost-column.sql` — bổ sung giá vốn cho `ProductDB`.
- `docs/db/add-order-event-outbox.sql` — thêm transactional outbox vào `OrderDB`; giá vốn lịch sử cũ không được suy đoán từ giá vốn sản phẩm hiện tại.
- `docs/db/add-order-unknown-cost.sql` — nâng cấp `OrderDB` để biểu diễn giá vốn lịch sử chưa biết bằng `NULL`.
- `docs/db/add-product-event-outbox.sql` — thêm transactional outbox vào `ProductDB`.
- `docs/db/add-report-event-inbox.sql` — thêm khóa chống xử lý lặp sự kiện vào `ReportingDB`.
- `docs/db/add-report-unknown-cost.sql` — nâng cấp các projection trong `ReportingDB` để lưu giá vốn/lợi nhuận chưa biết bằng `NULL`.

Với database cũ, chạy migration outbox cho hai database nghiệp vụ và migration inbox cho `ReportingDB` trước khi khởi động service. Nếu cần đánh dấu giá vốn lịch sử chưa lưu là chưa biết, chạy thêm `add-order-unknown-cost.sql` và `add-report-unknown-cost.sql`; các migration này đặt giá vốn cũ bằng `0` thành `NULL`, không thay bằng giá vốn hiện tại.

`ReportingDB.sql` chỉ tạo schema, không chèn dữ liệu báo cáo mẫu. Các báo cáo được tạo từ sự kiện do Order/Product Service phát qua RabbitMQ. Để dựng lại projection từ dữ liệu hiện có, dừng Order, Product và Reporting Service, chạy `docs/db/rebuild-reporting-projections.sql`, rồi khởi động lại các service. Script chỉ xóa dữ liệu projection/log trong ReportingDB và reset hai dấu mốc snapshot; không xóa đơn hàng, sản phẩm hoặc outbox nghiệp vụ. Trong lúc snapshot được phát lại, báo cáo sẽ trống hoặc cập nhật dần. Giá vốn/lợi nhuận lịch sử không xác định sẽ hiển thị “Chưa xác định”.

Mỗi dịch vụ chỉ cần quyền truy cập database do mình sở hữu. Order Service vẫn gọi Product Service qua API để xác thực sản phẩm và điều chỉnh tồn kho; Reporting Service chỉ truy cập `ReportingDB`.

### 2. Cấu hình bí mật và kết nối

Tạo file cấu hình cục bộ từ mẫu:

```powershell
Copy-Item .env.example .env
notepad .env
```

Điền thông tin SQL Server, JWT secret và tài khoản RabbitMQ vào `.env`. Dùng cùng một `JWT_SECRET` đủ dài cho cả bốn dịch vụ. `start-all-services.bat` đọc file này khi khởi chạy; `.env` đã được Git bỏ qua, không commit file chứa giá trị thật. Các file `application.conf` chỉ tham chiếu biến môi trường, không chứa mật khẩu/secret.

### 3. Cài thư viện giao diện

```powershell
cd frontend
npm install
cd ..
```

## Khởi chạy

Khởi động dịch vụ RabbitMQ trên Windows và SQL Server trước. Bản cài hiện tại dùng Erlang tại `D:\Erlang`, RabbitMQ tại `D:\RabbitMQ\rabbitmq_server-4.4.2` và dữ liệu/log tại `D:\RabbitMQ\data`. Tài khoản RabbitMQ cần khớp với `RABBITMQ_USERNAME` và `RABBITMQ_PASSWORD` trong `.env`; tạo tài khoản tương ứng một lần trong RabbitMQ.

```powershell
$env:ERLANG_HOME = "D:\Erlang"
$env:RABBITMQ_BASE = "D:\RabbitMQ\data"
$rabbitmqCtl = "D:\RabbitMQ\rabbitmq_server-4.4.2\sbin\rabbitmqctl.bat"
$envLines = Get-Content .env | Where-Object { $_ -and -not $_.StartsWith('#') }
foreach ($line in $envLines) { $name, $value = $line -split '=', 2; Set-Item -Path "Env:$name" -Value $value }
& $rabbitmqCtl add_user $env:RABBITMQ_USERNAME $env:RABBITMQ_PASSWORD
& $rabbitmqCtl set_permissions -p / $env:RABBITMQ_USERNAME ".*" ".*" ".*"
```

Nếu cài RabbitMQ vào đường dẫn khác, cập nhật `$rabbitmqCtl` tương ứng. Sau đó chạy từ thư mục gốc:

```bat
start-all-services.bat
```

Tập lệnh kiểm tra RabbitMQ đang lắng nghe tại `localhost:5672`, rồi mở cửa sổ riêng cho bốn dịch vụ Java và frontend. Frontend tự chạy `npm install`.

Mở giao diện tại **http://localhost:3000**. Tài khoản phát triển được tạo bởi `AuthDB.sql`; chỉ dùng tài khoản seed trong môi trường phát triển và đổi mật khẩu trước khi triển khai.

Báo cáo được cập nhật bất đồng bộ sau khi sự kiện được xử lý; độ trễ thường khoảng một vài giây.

### Chạy riêng từng thành phần

Mở một cửa sổ terminal cho mỗi lệnh:

```powershell
cd services\auth-service
sbt -Dhttp.port=9001 run
```

```powershell
cd services\product-service
sbt -Dhttp.port=9002 run
```

```powershell
cd services\order-service
sbt -Dhttp.port=9003 run
```

```powershell
cd services\reporting-service
sbt -Dhttp.port=9004 run
```

```powershell
cd frontend
npm start
```

## Kiểm tra trạng thái

Mở các địa chỉ sau hoặc gọi bằng `curl.exe`:

| Dịch vụ | Health check |
|---|---|
| Auth | `http://localhost:9001/health` |
| Product | `http://localhost:9002/health` |
| Order | `http://localhost:9003/health` |
| Reporting | `http://localhost:9004/health` |
| Frontend | `http://localhost:3000` |
| RabbitMQ | `localhost:5672` (AMQP) |

## API chính

Các API nghiệp vụ yêu cầu header `Authorization: Bearer <JWT>`.

### Auth Service — cổng 9001

| Phương thức | Đường dẫn | Chức năng |
|---|---|---|
| `POST` | `/api/auth/login` | Đăng nhập bằng JSON `{ "userName": "...", "password": "..." }` |
| `POST` | `/api/auth/verify` | Xác thực JWT |
| `GET` | `/health` | Kiểm tra dịch vụ |

Các đường dẫn tương thích `/login` và `/auth` cũng được hỗ trợ.

### Product Service — cổng 9002

| Phương thức | Đường dẫn | Chức năng |
|---|---|---|
| `GET` | `/api/products` | Danh sách sản phẩm; hỗ trợ tìm kiếm theo query |
| `GET` | `/api/products/:id` | Chi tiết sản phẩm |
| `POST` | `/api/products` | Tạo sản phẩm |
| `PUT` | `/api/products/:id` | Cập nhật sản phẩm |
| `DELETE` | `/api/products/:id` | Xóa sản phẩm |
| `POST` | `/api/products/:id/increase-stock` | Tăng tồn kho |
| `POST` | `/api/products/:id/decrease-stock` | Giảm tồn kho |

### Order Service — cổng 9003

| Phương thức | Đường dẫn | Chức năng |
|---|---|---|
| `GET` | `/api/orders` | Danh sách đơn hàng; có thể lọc bằng `search` và `status` |
| `GET` | `/api/orders/status/:status` | Lọc theo trạng thái |
| `GET` | `/api/orders/:id` | Chi tiết đơn hàng |
| `POST` | `/api/orders` | Tạo đơn hàng và kiểm tra tồn kho |
| `PUT` | `/api/orders/:id` | Cập nhật đơn hàng |
| `PATCH` | `/api/orders/:id/status` | Cập nhật trạng thái |
| `DELETE` | `/api/orders/:id` | Xóa đơn hàng |

Khi hủy hoặc xóa đơn phù hợp, Order Service phối hợp với Product Service để hoàn tồn kho.

### Reporting Service — cổng 9004

| Phương thức | Đường dẫn | Chức năng |
|---|---|---|
| `GET` | `/api/reports/dashboard` | Tổng quan |
| `GET` | `/api/reports/products` | Báo cáo sản phẩm |
| `GET` | `/api/reports/orders` | Báo cáo đơn hàng |
| `GET` | `/api/reports/revenue` | Doanh thu |
| `GET` | `/api/reports/profit` | Lợi nhuận |
| `GET` | `/api/reports/inventory` | Tồn kho |

Chi tiết request/response xem tại [docs/API_DOCUMENTATION.md](docs/API_DOCUMENTATION.md).

## Cấu trúc dự án

```text
.
├── services/
│   ├── auth-service/
│   ├── product-service/
│   ├── order-service/
│   └── reporting-service/
├── frontend/
│   ├── public/
│   │   ├── css/
│   │   ├── shared/
│   │   ├── products/
│   │   ├── orders/
│   │   └── reports/
│   └── server.js
├── docs/
│   ├── db/
│   └── API_DOCUMENTATION.md
├── .gitignore
├── start-all-services.bat
└── README.md
```

## Kiểm thử

Chạy kiểm thử của từng dịch vụ Java từ thư mục dịch vụ tương ứng:

```powershell
sbt test
```

Kiểm tra cú pháp các script giao diện:

```powershell
node --check frontend\public\shared\auth.js
node --check frontend\public\orders\orders.js
node --check frontend\public\products\products.js
node --check frontend\public\reports\reports.js
```

## Xử lý sự cố

- **Dịch vụ không khởi động:** kiểm tra phiên bản `java -version`, `sbt --version`, cấu hình SQL Server và các cổng 9001–9004.
- **Lỗi kết nối cơ sở dữ liệu:** kiểm tra SQL Server, TCP/IP, cổng 1433 và thông tin trong `application.conf`.
- **Lỗi xác thực JWT:** bảo đảm `JWT_SECRET` giống nhau giữa bốn dịch vụ; sau khi đổi secret, đăng nhập lại để lấy token mới.
- **Lỗi CORS khi cập nhật trạng thái:** Order Service cần cho phép phương thức `PATCH`; khởi động lại dịch vụ sau khi sửa cấu hình.
- **Báo cáo không đọc được dữ liệu:** xác nhận `ReportingDB` đã được tạo, Reporting Service có quyền trên database này và RabbitMQ đang chuyển được sự kiện.
- **Báo cáo chưa cập nhật:** xác nhận RabbitMQ đang chạy tại `localhost:5672`, đã áp dụng các migration outbox/inbox, và xem `OutboxEvents.LastError` cùng hàng đợi `greenflow.reporting.dead-letter`.
- **Cổng đang được sử dụng:** đóng cửa sổ dịch vụ cũ đang chạy hoặc giải phóng cổng trước khi khởi động lại.

## Tài liệu

- [Tài liệu API](docs/API_DOCUMENTATION.md)
- Script tạo dữ liệu: `docs/db/`
- Hướng dẫn riêng của Order Service: `services/order-service/README.md`
- Hướng dẫn riêng của Product Service: `services/product-service/README.md`
