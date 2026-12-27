-- =============================================
-- DATABASE: ReportingDB (Độc lập cho Reporting Service - Chuẩn SOA)
-- Reporting Service chỉ sở hữu cơ sở dữ liệu này.
-- Dữ liệu được nhận bất đồng bộ qua RabbitMQ; không đọc trực tiếp database nghiệp vụ.
-- =============================================

IF DB_ID(N'ReportingDB') IS NULL
    CREATE DATABASE ReportingDB;
GO

USE ReportingDB;
GO

-- =============================================
-- 1. BẢNG BÁO CÁO / TỔNG HỢP THEO SẢN PHẨM
-- Lưu trữ snapshot tồn kho, số lượng đã bán, doanh thu, chi phí, lợi nhuận
-- =============================================
IF OBJECT_ID(N'dbo.ProductReportSummary', N'U') IS NULL
BEGIN
    CREATE TABLE ProductReportSummary (
        ProductID INT NOT NULL PRIMARY KEY,
        ProductName NVARCHAR(150) NOT NULL,
        StockQuantity INT NOT NULL DEFAULT 0,          -- Hàng tồn hiện tại (đồng bộ từ Product Service)
        SoldQuantity INT NOT NULL DEFAULT 0,           -- Hàng bán được (tính từ đơn hợp lệ / không bị hủy)
        TotalRevenue DECIMAL(18,2) NOT NULL DEFAULT 0, -- Doanh thu theo sản phẩm
        TotalCost DECIMAL(18,2) NULL,                  -- NULL nếu thiếu giá vốn lịch sử
        TotalProfit AS (TotalRevenue - TotalCost) PERSISTED, -- Lợi nhuận theo sản phẩm
        LastSyncedAt DATETIME2 NOT NULL DEFAULT SYSDATETIME(),

        CONSTRAINT CK_ProductReport_Stock CHECK (StockQuantity >= 0),
        CONSTRAINT CK_ProductReport_Sold CHECK (SoldQuantity >= 0),
        CONSTRAINT CK_ProductReport_Revenue CHECK (TotalRevenue >= 0),
        CONSTRAINT CK_ProductReport_Cost CHECK (TotalCost IS NULL OR TotalCost >= 0)
    );
END;
GO

-- =============================================
-- 2. BẢNG BÁO CÁO / TỔNG HỢP THEO ĐƠN HÀNG
-- Lưu trữ doanh thu, chi phí, lợi nhuận, số lượng sản phẩm & trạng thái đơn
-- =============================================
IF OBJECT_ID(N'dbo.OrderReportSummary', N'U') IS NULL
BEGIN
    CREATE TABLE OrderReportSummary (
        OrderID BIGINT NOT NULL PRIMARY KEY,
        CustomerName NVARCHAR(150) NOT NULL,
        OrderStatus VARCHAR(30) NOT NULL,
        TotalItems INT NOT NULL DEFAULT 0,             -- Tổng số lượng món trong đơn
        Revenue DECIMAL(18,2) NOT NULL DEFAULT 0,      -- Doanh thu đơn hàng
        Cost DECIMAL(18,2) NULL,                       -- NULL nếu thiếu giá vốn lịch sử
        Profit AS (Revenue - Cost) PERSISTED,          -- Lợi nhuận đơn hàng
        OrderedAt DATETIME2 NOT NULL DEFAULT SYSDATETIME(),
        LastSyncedAt DATETIME2 NOT NULL DEFAULT SYSDATETIME(),

        CONSTRAINT CK_OrderReport_Status CHECK (
            OrderStatus IN ('PENDING', 'CONFIRMED', 'SHIPPED', 'COMPLETED', 'CANCELLED')
        ),
        CONSTRAINT CK_OrderReport_Items CHECK (TotalItems >= 0),
        CONSTRAINT CK_OrderReport_Revenue CHECK (Revenue >= 0),
        CONSTRAINT CK_OrderReport_Cost CHECK (Cost IS NULL OR Cost >= 0)
    );
END;
GO

-- =============================================
-- 3. BẢNG CHI TIẾT TỪNG MÓN TRONG ĐƠN CHO BÁO CÁO
-- Giúp truy vấn chi tiết sản phẩm bán ra theo từng đơn hàng mà không gọi sang OrderDB
-- =============================================
IF OBJECT_ID(N'dbo.OrderReportItems', N'U') IS NULL
BEGIN
    CREATE TABLE OrderReportItems (
        OrderReportItemID BIGINT IDENTITY(1,1) PRIMARY KEY,
        OrderID BIGINT NOT NULL,
        ProductID INT NOT NULL,
        ProductName NVARCHAR(150) NOT NULL,
        Quantity INT NOT NULL,
        UnitPrice DECIMAL(18,2) NOT NULL,
        UnitCost DECIMAL(18,2) NULL,
        Revenue AS (CAST(Quantity AS DECIMAL(18,2)) * UnitPrice) PERSISTED,
        Cost AS (CAST(Quantity AS DECIMAL(18,2)) * UnitCost) PERSISTED,
        Profit AS (CAST(Quantity AS DECIMAL(18,2)) * (UnitPrice - UnitCost)) PERSISTED,

        CONSTRAINT FK_OrderReportItems_OrderReportSummary
            FOREIGN KEY (OrderID) REFERENCES OrderReportSummary(OrderID),
        CONSTRAINT CK_OrderReportItems_Qty CHECK (Quantity > 0),
        CONSTRAINT CK_OrderReportItems_UnitPrice CHECK (UnitPrice >= 0),
        CONSTRAINT CK_OrderReportItems_UnitCost CHECK (UnitCost IS NULL OR UnitCost >= 0)
    );
END;
GO

-- =============================================
-- 4. BẢNG NHẬT KÝ ĐỒNG BỘ (IDEMPOTENCY / AUDIT SOA)
-- Tránh xử lý trùng event/sync khi các service đẩy dữ liệu sang
-- =============================================
IF OBJECT_ID(N'dbo.ReportSyncLogs', N'U') IS NULL
BEGIN
    CREATE TABLE ReportSyncLogs (
        SyncLogID BIGINT IDENTITY(1,1) PRIMARY KEY,
        EventID UNIQUEIDENTIFIER NOT NULL,
        SourceService VARCHAR(50) NOT NULL,            -- VD: 'OrderService', 'ProductService'
        EventType VARCHAR(60) NOT NULL,                -- VD: 'ORDER_SYNCED', 'STOCK_SYNCED'
        ReferenceID VARCHAR(100) NOT NULL,             -- VD: 'ORDER-4', 'PRODUCT-1'
        PayloadSummary NVARCHAR(500) NULL,
        SyncedAt DATETIME2 NOT NULL DEFAULT SYSDATETIME(),

        CONSTRAINT UQ_ReportSyncLogs_EventID UNIQUE (EventID)
    );
END;
GO

-- =============================================
-- INDEXES TỐI ƯU BÁO CÁO
-- =============================================
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_OrderReportSummary_Status_OrderedAt' AND object_id = OBJECT_ID(N'dbo.OrderReportSummary'))
    CREATE INDEX IX_OrderReportSummary_Status_OrderedAt
    ON OrderReportSummary(OrderStatus, OrderedAt);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_OrderReportItems_ProductID' AND object_id = OBJECT_ID(N'dbo.OrderReportItems'))
    CREATE INDEX IX_OrderReportItems_ProductID
    ON OrderReportItems(ProductID);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_OrderReportItems_OrderID' AND object_id = OBJECT_ID(N'dbo.OrderReportItems'))
    CREATE INDEX IX_OrderReportItems_OrderID
    ON OrderReportItems(OrderID);
GO

-- =============================================
-- CÂU LỆNH KIỂM TRA BÁO CÁO (CHỈ TRONG ReportingDB)
-- =============================================

-- 1. Báo cáo theo sản phẩm (tồn, bán, doanh thu, chi phí, lợi nhuận)
SELECT
    ProductID,
    ProductName,
    StockQuantity,
    SoldQuantity,
    TotalRevenue,
    TotalCost,
    TotalProfit
FROM ProductReportSummary
ORDER BY ProductID;
GO

-- 2. Báo cáo theo đơn hàng (doanh thu, chi phí, lợi nhuận)
SELECT
    OrderID,
    CustomerName,
    OrderStatus,
    TotalItems,
    Revenue,
    Cost,
    Profit,
    OrderedAt
FROM OrderReportSummary
ORDER BY OrderID;
GO

-- 3. Tổng quan toàn hệ thống báo cáo
SELECT
    ISNULL(SUM(StockQuantity), 0) AS TotalStockQuantity,
    ISNULL(SUM(SoldQuantity), 0)  AS TotalSoldQuantity,
    ISNULL(SUM(TotalRevenue), 0)  AS TotalRevenue,
    ISNULL(SUM(TotalCost), 0)     AS TotalCost,
    ISNULL(SUM(TotalProfit), 0)   AS TotalProfit
FROM ProductReportSummary;
GO
