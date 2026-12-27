USE ReportingDB;
GO

IF COL_LENGTH(N'dbo.ReportSyncLogs', N'EventID') IS NULL
BEGIN
    ALTER TABLE dbo.ReportSyncLogs ADD EventID UNIQUEIDENTIFIER NULL;
END;
GO

UPDATE dbo.ReportSyncLogs
SET EventID = NEWID()
WHERE EventID IS NULL;
GO

IF EXISTS (
    SELECT 1
    FROM sys.key_constraints
    WHERE name = N'UQ_ReportSyncLogs_SourceEventRef'
      AND parent_object_id = OBJECT_ID(N'dbo.ReportSyncLogs')
)
BEGIN
    ALTER TABLE dbo.ReportSyncLogs
        DROP CONSTRAINT UQ_ReportSyncLogs_SourceEventRef;
END;
GO

IF COL_LENGTH(N'dbo.ReportSyncLogs', N'EventID') IS NOT NULL
    ALTER TABLE dbo.ReportSyncLogs ALTER COLUMN EventID UNIQUEIDENTIFIER NOT NULL;
GO

IF NOT EXISTS (
    SELECT 1
    FROM sys.key_constraints
    WHERE name = N'UQ_ReportSyncLogs_EventID'
      AND parent_object_id = OBJECT_ID(N'dbo.ReportSyncLogs')
)
BEGIN
    ALTER TABLE dbo.ReportSyncLogs
        ADD CONSTRAINT UQ_ReportSyncLogs_EventID UNIQUE (EventID);
END;
GO
