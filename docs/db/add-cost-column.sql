-- =============================================
-- THÊM CỘT COST VÀO BẢNG PRODUCTS
-- =============================================

USE ProductDB;
GO

-- Kiểm tra xem cột Cost đã tồn tại chưa
IF NOT EXISTS (
    SELECT * FROM sys.columns 
    WHERE object_id = OBJECT_ID('Products') 
    AND name = 'Cost'
)
BEGIN
    -- Thêm cột Cost (Chi phí)
    ALTER TABLE Products
    ADD Cost DECIMAL(18,2) NULL;
    
    PRINT 'Column Cost added successfully';
END
ELSE
BEGIN
    PRINT 'Column Cost already exists';
END
GO

-- Cập nhật giá trị mặc định cho Cost (70% của Price)
UPDATE Products
SET Cost = Price * 0.7
WHERE Cost IS NULL;
GO

-- Thêm constraint kiểm tra Cost >= 0
IF NOT EXISTS (
    SELECT * FROM sys.check_constraints
    WHERE name = 'CK_Products_Cost'
)
BEGIN
    ALTER TABLE Products
    ADD CONSTRAINT CK_Products_Cost CHECK (Cost >= 0);
    
    PRINT 'Constraint CK_Products_Cost added successfully';
END
GO

-- Xem kết quả
SELECT ProductID, ProductName, Price, Cost, StockQuantity 
FROM Products;
GO
