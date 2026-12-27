-- =============================================
-- DATABASE: AuthDB
-- Độc lập cho Authentication Service - Chuẩn SOA
-- =============================================

IF DB_ID(N'AuthDB') IS NULL
    CREATE DATABASE AuthDB;
GO

USE AuthDB;
GO

-- =============================================
-- BẢNG USER - Lưu thông tin người dùng và JWT Token
-- =============================================

IF OBJECT_ID(N'dbo.[User]', N'U') IS NULL
BEGIN
    CREATE TABLE [User] (
        IdUser INT IDENTITY(1,1) PRIMARY KEY,
        UserName NVARCHAR(255) NOT NULL UNIQUE,
        Password NVARCHAR(255) NOT NULL,
        Token NVARCHAR(1000) NULL,
        CreatedAt DATETIME2 NOT NULL DEFAULT SYSDATETIME(),
        UpdatedAt DATETIME2 NULL,
        LastLogin DATETIME2 NULL,

        CONSTRAINT CK_User_UserName CHECK (LEN(UserName) >= 3),
        CONSTRAINT CK_User_Password CHECK (LEN(Password) >= 6)
    );
END;
GO

-- =============================================
-- INDEX
-- =============================================

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_User_UserName' AND object_id = OBJECT_ID(N'dbo.[User]'))
    CREATE INDEX IX_User_UserName ON [User](UserName);
GO

-- =============================================
-- SEED DATA - Tài khoản mặc định
-- LƯU Ý: Password đã được mã hóa BCrypt (cost factor 10)
-- Password gốc: "123456" -> BCrypt: "$2a$10$WyYTZsbZ.CPSZl99ysgWXuIaum/DDRDHxr9vibUWFHNxfVl0rezY6"
-- 
-- Để tạo BCrypt hash cho password khác, dùng công cụ online:
-- https://bcrypt-generator.com/ (chọn Rounds: 10)
-- hoặc dùng code Java: PasswordUtil.hashPassword("your-password")
-- =============================================

INSERT INTO [User] (UserName, Password)
VALUES
    (N'admin', N'$2a$10$WyYTZsbZ.CPSZl99ysgWXuIaum/DDRDHxr9vibUWFHNxfVl0rezY6'),     -- BCrypt của "123456"
    (N'user1', N'$2a$10$WyYTZsbZ.CPSZl99ysgWXuIaum/DDRDHxr9vibUWFHNxfVl0rezY6'),      -- BCrypt của "123456"
    (N'testuser', N'$2a$10$WyYTZsbZ.CPSZl99ysgWXuIaum/DDRDHxr9vibUWFHNxfVl0rezY6');  -- BCrypt của "123456"
GO

-- =============================================
-- KIỂM TRA
-- =============================================

SELECT * FROM [User];
GO
