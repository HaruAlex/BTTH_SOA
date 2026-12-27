/**
 * ========================================
 * MÁY CHỦ FRONTEND - HỆ THỐNG QUẢN LÝ ĐƠN HÀNG SOA
 * ========================================
 * 
 * Mục đích: Cung cấp giao diện web thống nhất cho hệ thống
 * Chạy trên cổng: 3000
 * Framework: Node.js/Express
 * 
 * Chức năng:
 * - Phục vụ giao diện HTML/CSS/JS
 * - Hỗ trợ CORS để gọi API từ các dịch vụ backend
 * - Định tuyến để các trang khác nhau
 * - Xử lý lỗi 404 khi không tìm thấy trang
 */

const express = require('express');
const cors = require('cors');
const path = require('path');

const app = express();
const PORT = 3000;

// ============================================
// MIDDLEWARE - Cấu hình yêu cầu xử lý
// ============================================

// Bật CORS để frontend có thể gọi API từ các dịch vụ khác
app.use(cors());

// Phục vụ các tệp static từ thư mục public
app.use(express.static(path.join(__dirname, 'public')));

// Parse JSON từ request body
app.use(express.json());

// ============================================
// ROUTES - Định tuyến các trang chính
// ============================================

/**
 * Trang Chủ - Tổng quan hệ thống
 * GET: http://localhost:3000/
 */
app.get('/', (req, res) => {
    res.sendFile(path.join(__dirname, 'public', 'index.html'));
});

/**
 * Trang Quản Lý Sản Phẩm
 * GET: http://localhost:3000/products
 */
app.get('/products', (req, res) => {
    res.sendFile(path.join(__dirname, 'public', 'products', 'index.html'));
});

/**
 * Trang Quản Lý Đơn Hàng
 * GET: http://localhost:3000/orders
 */
app.get('/orders', (req, res) => {
    res.sendFile(path.join(__dirname, 'public', 'orders', 'index.html'));
});

/**
 * Trang Báo Cáo & Thống Kê
 * GET: http://localhost:3000/reports
 */
app.get('/reports', (req, res) => {
    res.sendFile(path.join(__dirname, 'public', 'reports', 'index.html'));
});

/**
 * API kiểm tra trạng thái dịch vụ (tuỳ chọn)
 * GET: http://localhost:3000/api/services/status
 */
app.get('/api/services/status', (req, res) => {
    res.json({
        status: 'Máy chủ Frontend đang chạy',
        port: PORT,
        services: {
            auth: 'http://localhost:9001',
            product: 'http://localhost:9002',
            order: 'http://localhost:9003',
            reporting: 'http://localhost:9004'
        }
    });
});

/**
 * Xử lý lỗi 404 - Khi không tìm thấy trang
 * Trả về trang lỗi custom
 */
app.use((req, res) => {
    res.status(404).sendFile(path.join(__dirname, 'public', '404.html'));
});

// ============================================
// KHỞI ĐỘNG MÁYA CHỦ
// ============================================

app.listen(PORT, () => {
    console.log(`\n========================================`);
    console.log(`Frontend Server chạy tại: http://localhost:${PORT}`);
    console.log(`========================================\n`);
    console.log(`Các trang có sẵn:\n`);
    console.log(`  - Trang Chủ: http://localhost:${PORT}/`);
    console.log(`  - Sản Phẩm: http://localhost:${PORT}/products`);
    console.log(`  - Đơn Hàng: http://localhost:${PORT}/orders`);
    console.log(`  - Báo Cáo: http://localhost:${PORT}/reports`);
    console.log(`\n========================================\n`);
});
