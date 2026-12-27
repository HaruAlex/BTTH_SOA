USE ProductDB;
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
