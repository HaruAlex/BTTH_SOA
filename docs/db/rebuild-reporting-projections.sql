/*
    Chạy khi đã dừng Order, Product và Reporting Service.
    Chỉ xóa projection/log thuộc ReportingDB và yêu cầu phát lại snapshot.
    Không xóa đơn hàng, sản phẩm hay outbox nghiệp vụ.
*/

IF DB_ID(N'ReportingDB') IS NULL OR DB_ID(N'OrderDB') IS NULL OR DB_ID(N'ProductDB') IS NULL
    THROW 50001, 'ReportingDB, OrderDB, and ProductDB must exist before rebuilding projections.', 1;
GO

SET ANSI_NULLS ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_PADDING ON;
SET ANSI_WARNINGS ON;
SET ARITHABORT ON;
SET CONCAT_NULL_YIELDS_NULL ON;
SET NUMERIC_ROUNDABORT OFF;
GO

SET XACT_ABORT ON;
BEGIN TRY
    BEGIN TRANSACTION;

    DELETE FROM ReportingDB.dbo.OrderReportItems;
    DELETE FROM ReportingDB.dbo.OrderReportSummary;
    DELETE FROM ReportingDB.dbo.ProductReportSummary;
    DELETE FROM ReportingDB.dbo.ReportSyncLogs;

    DELETE FROM OrderDB.dbo.OutboxState
    WHERE StateKey = N'initial-order-snapshot-v1';

    DELETE FROM ProductDB.dbo.OutboxState
    WHERE StateKey = N'initial-product-snapshot-v1';

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0
        ROLLBACK TRANSACTION;
    THROW;
END CATCH;
GO

SELECT
    (SELECT COUNT(*) FROM ReportingDB.dbo.OrderReportSummary) AS OrderProjectionRows,
    (SELECT COUNT(*) FROM ReportingDB.dbo.ProductReportSummary) AS ProductProjectionRows,
    (SELECT COUNT(*) FROM ReportingDB.dbo.ReportSyncLogs) AS ProcessedEventRows;
GO
