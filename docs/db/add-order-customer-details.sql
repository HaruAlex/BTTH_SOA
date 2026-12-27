USE OrderDB;
GO

IF COL_LENGTH(N'dbo.Orders', N'CustomerEmail') IS NULL
    ALTER TABLE dbo.Orders ADD CustomerEmail NVARCHAR(255) NULL;
GO

IF COL_LENGTH(N'dbo.Orders', N'CustomerAddress') IS NULL
    ALTER TABLE dbo.Orders ADD CustomerAddress NVARCHAR(500) NULL;
GO
