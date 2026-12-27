USE OrderDB;
GO

IF COL_LENGTH(N'dbo.OrderItems', N'UnitCost') IS NULL
BEGIN
    ALTER TABLE dbo.OrderItems
        ADD UnitCost DECIMAL(18,2) NULL;
END;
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
BEGIN
    ALTER TABLE dbo.OrderItems DROP CONSTRAINT CK_OrderItems_UnitCost;
END;
GO

IF COL_LENGTH(N'dbo.OrderItems', N'UnitCost') IS NOT NULL
BEGIN
    ALTER TABLE dbo.OrderItems ALTER COLUMN UnitCost DECIMAL(18,2) NULL;
    UPDATE dbo.OrderItems SET UnitCost = NULL WHERE UnitCost = 0;
    ALTER TABLE dbo.OrderItems
        ADD CONSTRAINT CK_OrderItems_UnitCost
        CHECK (UnitCost IS NULL OR UnitCost >= 0);
END;
GO

IF OBJECT_ID(N'dbo.OutboxEvents', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.OutboxEvents (
        EventID UNIQUEIDENTIFIER NOT NULL PRIMARY KEY,
        EventType NVARCHAR(100) NOT NULL,
        AggregateID NVARCHAR(100) NOT NULL,
        Payload NVARCHAR(MAX) NOT NULL,
        OccurredAt DATETIME2 NOT NULL DEFAULT SYSDATETIME(),
        PublishedAt DATETIME2 NULL,
        Attempts INT NOT NULL DEFAULT 0,
        LastError NVARCHAR(2000) NULL
    );
    CREATE INDEX IX_OutboxEvents_Pending
        ON dbo.OutboxEvents(PublishedAt, OccurredAt);
END;
GO

IF OBJECT_ID(N'dbo.OutboxState', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.OutboxState (
        StateKey NVARCHAR(100) NOT NULL PRIMARY KEY,
        CompletedAt DATETIME2 NOT NULL DEFAULT SYSDATETIME()
    );
END;
GO
