CREATE DATABASE soa_auth;
GO

USE soa_auth;
GO

CREATE TABLE users (
    id INT IDENTITY(1,1) PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    created_at DATETIME DEFAULT GETDATE()
);

-- Thêm bộ tài khoản đa dạng để test phân quyền/đăng nhập
INSERT INTO users (username, password) VALUES 
('admin', '123456'),
('manager', '123456'),
('nhanvien_kho', '123456'),
('nhanvien_banhang', '123456');
GO