USE OrderDB;
GO

DECLARE @UnitCostDefault SYSNAME;
DECLARE @DropDefaultSql NVARCHAR(MAX);
SELECT @UnitCostDefault = dc.name
FROM sys.default_constraints dc
INNER JOIN sys.columns c ON c.object_id = dc.parent_object_id
    AND c.column_id = dc.parent_column_id
WHERE dc.parent_object_id = OBJECT_ID(N'dbo.OrderItems')
  AND c.name = N'UnitCost';

IF @UnitCostDefault IS NOT NULL
BEGIN
    SET @DropDefaultSql = N'ALTER TABLE dbo.OrderItems DROP CONSTRAINT ' + QUOTENAME(@UnitCostDefault);
    EXEC sp_executesql @DropDefaultSql;
END;
GO

IF EXISTS (
    SELECT 1 FROM sys.check_constraints
    WHERE name = N'CK_OrderItems_UnitCost'
      AND parent_object_id = OBJECT_ID(N'dbo.OrderItems')
)
    ALTER TABLE dbo.OrderItems DROP CONSTRAINT CK_OrderItems_UnitCost;
GO

ALTER TABLE dbo.OrderItems ALTER COLUMN UnitCost DECIMAL(18,2) NULL;
UPDATE dbo.OrderItems SET UnitCost = NULL WHERE UnitCost = 0;

ALTER TABLE dbo.OrderItems
    ADD CONSTRAINT CK_OrderItems_UnitCost
    CHECK (UnitCost IS NULL OR UnitCost >= 0);
GO
