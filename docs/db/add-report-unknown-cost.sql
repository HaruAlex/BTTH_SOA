USE ReportingDB;
GO

SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET ARITHABORT ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET NUMERIC_ROUNDABORT OFF;
GO

DECLARE @CostDefault SYSNAME;
DECLARE @DropDefaultSql NVARCHAR(MAX);

SELECT @CostDefault = dc.name
FROM sys.default_constraints dc
INNER JOIN sys.columns c ON c.object_id = dc.parent_object_id
    AND c.column_id = dc.parent_column_id
WHERE dc.parent_object_id = OBJECT_ID(N'dbo.ProductReportSummary')
  AND c.name = N'TotalCost';
IF @CostDefault IS NOT NULL
BEGIN
    SET @DropDefaultSql = N'ALTER TABLE dbo.ProductReportSummary DROP CONSTRAINT ' + QUOTENAME(@CostDefault);
    EXEC sp_executesql @DropDefaultSql;
END;

SET @CostDefault = NULL;
SELECT @CostDefault = dc.name
FROM sys.default_constraints dc
INNER JOIN sys.columns c ON c.object_id = dc.parent_object_id
    AND c.column_id = dc.parent_column_id
WHERE dc.parent_object_id = OBJECT_ID(N'dbo.OrderReportSummary')
  AND c.name = N'Cost';
IF @CostDefault IS NOT NULL
BEGIN
    SET @DropDefaultSql = N'ALTER TABLE dbo.OrderReportSummary DROP CONSTRAINT ' + QUOTENAME(@CostDefault);
    EXEC sp_executesql @DropDefaultSql;
END;

SET @CostDefault = NULL;
SELECT @CostDefault = dc.name
FROM sys.default_constraints dc
INNER JOIN sys.columns c ON c.object_id = dc.parent_object_id
    AND c.column_id = dc.parent_column_id
WHERE dc.parent_object_id = OBJECT_ID(N'dbo.OrderReportItems')
  AND c.name = N'UnitCost';
IF @CostDefault IS NOT NULL
BEGIN
    SET @DropDefaultSql = N'ALTER TABLE dbo.OrderReportItems DROP CONSTRAINT ' + QUOTENAME(@CostDefault);
    EXEC sp_executesql @DropDefaultSql;
END;
GO

IF EXISTS (
    SELECT 1 FROM sys.computed_columns
    WHERE object_id = OBJECT_ID(N'dbo.ProductReportSummary')
      AND name = N'TotalProfit'
)
    ALTER TABLE dbo.ProductReportSummary DROP COLUMN TotalProfit;

IF EXISTS (
    SELECT 1 FROM sys.computed_columns
    WHERE object_id = OBJECT_ID(N'dbo.OrderReportSummary')
      AND name = N'Profit'
)
    ALTER TABLE dbo.OrderReportSummary DROP COLUMN Profit;

IF EXISTS (
    SELECT 1 FROM sys.computed_columns
    WHERE object_id = OBJECT_ID(N'dbo.OrderReportItems')
      AND name = N'Cost'
)
    ALTER TABLE dbo.OrderReportItems DROP COLUMN Cost;

IF EXISTS (
    SELECT 1 FROM sys.computed_columns
    WHERE object_id = OBJECT_ID(N'dbo.OrderReportItems')
      AND name = N'Profit'
)
    ALTER TABLE dbo.OrderReportItems DROP COLUMN Profit;
GO

IF EXISTS (
    SELECT 1 FROM sys.check_constraints
    WHERE name = N'CK_ProductReport_Cost'
      AND parent_object_id = OBJECT_ID(N'dbo.ProductReportSummary')
)
    ALTER TABLE dbo.ProductReportSummary DROP CONSTRAINT CK_ProductReport_Cost;

IF EXISTS (
    SELECT 1 FROM sys.check_constraints
    WHERE name = N'CK_OrderReport_Cost'
      AND parent_object_id = OBJECT_ID(N'dbo.OrderReportSummary')
)
    ALTER TABLE dbo.OrderReportSummary DROP CONSTRAINT CK_OrderReport_Cost;

IF EXISTS (
    SELECT 1 FROM sys.check_constraints
    WHERE name = N'CK_OrderReportItems_UnitCost'
      AND parent_object_id = OBJECT_ID(N'dbo.OrderReportItems')
)
    ALTER TABLE dbo.OrderReportItems DROP CONSTRAINT CK_OrderReportItems_UnitCost;
GO

ALTER TABLE dbo.ProductReportSummary ALTER COLUMN TotalCost DECIMAL(18,2) NULL;
ALTER TABLE dbo.OrderReportSummary ALTER COLUMN Cost DECIMAL(18,2) NULL;
ALTER TABLE dbo.OrderReportItems ALTER COLUMN UnitCost DECIMAL(18,2) NULL;

UPDATE dbo.OrderReportItems SET UnitCost = NULL WHERE UnitCost = 0;
UPDATE dbo.OrderReportSummary
SET Cost = NULL
WHERE OrderStatus <> 'CANCELLED'
  AND EXISTS (
      SELECT 1
      FROM dbo.OrderReportItems item
      WHERE item.OrderID = OrderReportSummary.OrderID
        AND item.UnitCost IS NULL
  );

UPDATE product
SET TotalCost = NULL
FROM dbo.ProductReportSummary product
WHERE EXISTS (
    SELECT 1
    FROM dbo.OrderReportItems item
    INNER JOIN dbo.OrderReportSummary orders ON orders.OrderID = item.OrderID
    WHERE item.ProductID = product.ProductID
      AND orders.OrderStatus <> 'CANCELLED'
      AND item.UnitCost IS NULL
);
GO

ALTER TABLE dbo.ProductReportSummary
    ADD CONSTRAINT CK_ProductReport_Cost
    CHECK (TotalCost IS NULL OR TotalCost >= 0);
ALTER TABLE dbo.OrderReportSummary
    ADD CONSTRAINT CK_OrderReport_Cost
    CHECK (Cost IS NULL OR Cost >= 0);
ALTER TABLE dbo.OrderReportItems
    ADD CONSTRAINT CK_OrderReportItems_UnitCost
    CHECK (UnitCost IS NULL OR UnitCost >= 0);

ALTER TABLE dbo.ProductReportSummary
    ADD TotalProfit AS (TotalRevenue - TotalCost) PERSISTED;
ALTER TABLE dbo.OrderReportSummary
    ADD Profit AS (Revenue - Cost) PERSISTED;
ALTER TABLE dbo.OrderReportItems
    ADD Cost AS (CAST(Quantity AS DECIMAL(18,2)) * UnitCost) PERSISTED;
ALTER TABLE dbo.OrderReportItems
    ADD Profit AS (CAST(Quantity AS DECIMAL(18,2)) * (UnitPrice - UnitCost)) PERSISTED;
GO
