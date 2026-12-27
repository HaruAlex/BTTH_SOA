/**
 * ========================================
 * BÁO CÁO & THỐNG KÊ - HỆ THỐNG FRONTEND
 * ========================================
 * 
 * Tệp: public/reports/reports.js
 * Mục đích: Hiển thị các báo cáo và thống kê dữ liệu
 * 
 * Chức năng chính:
 * - Hiển thị dashboard tổng hợp
 * - Báo cáo bán hàng theo sản phẩm
 * - Báo cáo đơn hàng
 * - Phân tích doanh thu
 * - Phân tích lợi nhuận
 * - Báo cáo tồn kho
 * 
 * API kết nối: http://localhost:9004/api/reports
 */

// ============================================
// BIẾN TOÀN CỤC
// ============================================

// URL API của Dịch Vụ Báo Cáo
const API_BASE_URL = 'http://localhost:9004/api/reports';

// ============================================
// KHỞI ĐỘNG - Chạy khi trang load
// ============================================

document.addEventListener('DOMContentLoaded', function() {
    console.log('✓ Hệ thống Báo Cáo & Thống Kê đã khởi động');
    
    // Tải dashboard mặc định khi trang load
    loadDashboard();
});

/**
 * Chuyển tab báo cáo
 * - Ẩn tab hiện tại
 * - Hiển thị tab được chọn
 * - Tải dữ liệu cho tab đó
 * 
 * @param {string} tabName - Tên tab (dashboard, product, order, revenue, profit, inventory)
 */
function switchTab(tabName, button) {
    // Ẩn tất cả nội dung tab
    document.querySelectorAll('.tab-content').forEach(tab => {
        tab.classList.remove('active');
    });
    
    // Bỏ active từ tất cả nút tab
    document.querySelectorAll('.tab-btn').forEach(btn => {
        btn.classList.remove('active');
    });
    
    // Hiển thị tab được chọn
    document.getElementById(tabName).classList.add('active');
    
    // Active nút tab được chọn
    button.classList.add('active');
    
    // Tải dữ liệu phù hợp cho tab
    switch(tabName) {
        case 'dashboard':
            loadDashboard();
            break;
        case 'product':
            loadProductReport();
            break;
        case 'order':
            loadOrderReport();
            break;
        case 'revenue':
            loadRevenueReport();
            break;
        case 'profit':
            loadProfitReport();
            break;
        case 'inventory':
            loadInventoryReport();
            break;
    }
}

/**
 * Tải dữ liệu Dashboard
 * - Lấy các chỉ số chính từ API
 * - Hiển thị thành các card thông tin
 * - Bao gồm: tổng sản phẩm, đơn hàng, doanh thu, lợi nhuận
 */
async function loadDashboard() {
    try {
        const data = await fetchReportJson('dashboard');
        
        // Xây dựng HTML các card dashboard
        const dashboard = `
            <div class="dashboard-card">
                <div class="dashboard-card-title">Tổng sản phẩm</div>
                <div class="dashboard-card-value">${data.totalProducts || 0}</div>
                <div class="dashboard-card-subtitle">Sản phẩm trong hệ thống</div>
            </div>

            <div class="dashboard-card">
                <div class="dashboard-card-title">Tổng đơn hàng</div>
                <div class="dashboard-card-value">${data.totalOrders || 0}</div>
                <div class="dashboard-card-subtitle">Đơn hàng toàn hệ thống</div>
            </div>

            <div class="dashboard-card">
                <div class="dashboard-card-title">Đơn hoàn thành</div>
                <div class="dashboard-card-value">${data.completedOrders || 0}</div>
                <div class="dashboard-card-subtitle">Đơn hàng đã giao</div>
            </div>

            <div class="dashboard-card">
                <div class="dashboard-card-title">Đơn chờ xử lý</div>
                <div class="dashboard-card-value">${data.pendingOrders || 0}</div>
                <div class="dashboard-card-subtitle">Đơn hàng chờ</div>
            </div>

            <div class="dashboard-card">
                <div class="dashboard-card-title">Doanh thu</div>
                <div class="dashboard-card-value number-currency">${formatCurrency(data.totalRevenue)}</div>
                <div class="dashboard-card-subtitle">Tổng doanh thu</div>
            </div>

            <div class="dashboard-card">
                <div class="dashboard-card-title">Sản phẩm đã bán</div>
                <div class="dashboard-card-value">${data.totalItemsSold || 0}</div>
                <div class="dashboard-card-subtitle">Số lượng bán được</div>
            </div>

            <div class="dashboard-card">
                <div class="dashboard-card-title">Số lượng tồn kho</div>
                <div class="dashboard-card-value">${data.totalStockQuantity || 0}</div>
                <div class="dashboard-card-subtitle">Tổng số sản phẩm còn trong kho</div>
            </div>

            <div class="dashboard-card">
                <div class="dashboard-card-title">Giá trị trung bình</div>
                <div class="dashboard-card-value number-currency">${formatCurrency(data.averageOrderValue)}</div>
                <div class="dashboard-card-subtitle">Giá trị đơn trung bình</div>
            </div>
        `;
        
        // Gán HTML vào container
        document.getElementById('dashboardCards').innerHTML = dashboard;
        
    } catch (error) {
        console.error('❌ Lỗi tải dashboard:', error);
        document.getElementById('dashboardCards').innerHTML = reportErrorMarkup(error);
        showToast('Không thể tải dashboard', 'error');
    }
}

/**
 * Load Product Report
 */
async function loadProductReport() {
    try {
        const data = await fetchReportJson('products', true);
        
        const rows = data.map(product => `
            <tr>
                <td>#${product.productId}</td>
                <td>${escapeHtml(product.productName)}</td>
                <td>${product.unitsSold || 0}</td>
                <td class="number-currency">${formatCurrency(product.totalRevenue)}</td>
                <td>${formatKnownCost(product.totalCost)}</td>
                <td class="${profitClass(product.profit)}">${formatKnownCost(product.profit)}</td>
            </tr>
        `).join('');
        
        document.getElementById('productTableBody').innerHTML = rows || '<tr><td colspan="6" class="text-center">Không có dữ liệu</td></tr>';
        
    } catch (error) {
        console.error('Error loading product report:', error);
        setReportError('productTableBody', 6, error);
        showToast('Không thể tải báo cáo sản phẩm', 'error');
    }
}

/**
 * Load Order Report
 */
async function loadOrderReport() {
    try {
        const data = await fetchReportJson('orders', true);
        
        const rows = data.map(order => `
            <tr>
                <td>#${order.orderId}</td>
                <td>${escapeHtml(order.customerName)}</td>
                <td>${order.totalItems}</td>
                <td class="number-currency">${formatCurrency(order.revenue)}</td>
                <td>${formatKnownCost(order.cost)}</td>
                <td class="${profitClass(order.profit)}">${formatKnownCost(order.profit)}</td>
                <td>${getStatusBadge(order.orderStatus)}</td>
                <td>${formatDate(order.orderedAt)}</td>
            </tr>
        `).join('');
        
        document.getElementById('orderTableBody').innerHTML = rows || '<tr><td colspan="8" class="text-center">Không có dữ liệu</td></tr>';
        
    } catch (error) {
        console.error('Error loading order report:', error);
        setReportError('orderTableBody', 8, error);
        showToast('Không thể tải báo cáo đơn hàng', 'error');
    }
}

/**
 * Load Revenue Report
 */
async function loadRevenueReport() {
    try {
        const data = await fetchReportJson('revenue', true);
        
        const totalRevenue = data.reduce((sum, p) => sum + (p.totalRevenue ? parseFloat(p.totalRevenue) : 0), 0);
        
        const rows = data.map(product => {
            const percentage = totalRevenue > 0 ? ((parseFloat(product.totalRevenue) / totalRevenue) * 100).toFixed(2) : 0;
            return `
                <tr>
                    <td>#${product.productId}</td>
                    <td>${escapeHtml(product.productName)}</td>
                    <td>${product.unitsSold || 0}</td>
                    <td class="number-currency">${formatCurrency(product.totalRevenue)}</td>
                    <td>${percentage}%</td>
                </tr>
            `;
        }).join('');
        
        document.getElementById('revenueTableBody').innerHTML = rows || '<tr><td colspan="5" class="text-center">Không có dữ liệu</td></tr>';
        
    } catch (error) {
        console.error('Error loading revenue report:', error);
        setReportError('revenueTableBody', 5, error);
        showToast('Không thể tải báo cáo doanh thu', 'error');
    }
}

/**
 * Load Profit Report
 */
async function loadProfitReport() {
    try {
        const data = await fetchReportJson('profit', true);
        
        const rows = data.map(product => {
            const margin = product.profit === null || product.profit === undefined
                ? 'Chưa xác định'
                : product.totalRevenue > 0
                    ? ((parseFloat(product.profit) / parseFloat(product.totalRevenue)) * 100).toFixed(2) + '%'
                    : '0%';
            
            return `
                <tr>
                    <td>#${product.productId}</td>
                    <td>${escapeHtml(product.productName)}</td>
                    <td class="number-currency">${formatCurrency(product.totalRevenue)}</td>
                    <td>${formatKnownCost(product.totalCost)}</td>
                    <td class="${profitClass(product.profit)}">${formatKnownCost(product.profit)}</td>
                    <td>${margin}</td>
                </tr>
            `;
        }).join('');
        
        document.getElementById('profitTableBody').innerHTML = rows || '<tr><td colspan="6" class="text-center">Không có dữ liệu</td></tr>';
        
    } catch (error) {
        console.error('Error loading profit report:', error);
        setReportError('profitTableBody', 6, error);
        showToast('Không thể tải báo cáo lợi nhuận', 'error');
    }
}

/**
 * Load Inventory Report
 */
async function loadInventoryReport() {
    try {
        const data = await fetchReportJson('inventory', true);
        
        const rows = data.map(product => {
            const stock = product.stockQuantity || 0;
            let status = '<span class="status-badge" style="background: #d4edda; color: #155724;">Có hàng</span>';
            if (stock === 0) {
                status = '<span class="status-badge" style="background: #f8d7da; color: #721c24;">Hết hàng</span>';
            } else if (stock < 10) {
                status = '<span class="status-badge" style="background: #fff3cd; color: #856404;">Sắp hết</span>';
            }
            
            return `
                <tr>
                    <td>#${product.productId}</td>
                    <td>${escapeHtml(product.productName)}</td>
                    <td>${stock}</td>
                    <td>${product.unitsSold}</td>
                    <td>${status}</td>
                </tr>
            `;
        }).join('');
        
        document.getElementById('inventoryTableBody').innerHTML = rows || '<tr><td colspan="5" class="text-center">Không có dữ liệu</td></tr>';
        
    } catch (error) {
        console.error('Error loading inventory report:', error);
        setReportError('inventoryTableBody', 5, error);
        showToast('Không thể tải báo cáo tồn kho', 'error');
    }
}

async function fetchReportJson(endpoint, expectArray = false) {
    const response = await fetchWithAuth(`${API_BASE_URL}/${endpoint}`);
    const contentType = response.headers.get('content-type') || '';
    if (!response.ok) {
        let details = '';
        if (contentType.toLowerCase().includes('application/json')) {
            const errorBody = await response.json();
            if (errorBody && typeof errorBody === 'object') {
                details = errorBody.error || errorBody.message || '';
            }
        }
        throw new Error(`Report API /${endpoint} returned HTTP ${response.status}${details ? `: ${details}` : ''}`);
    }

    if (!contentType.toLowerCase().includes('application/json')) {
        throw new Error(`Report API /${endpoint} returned non-JSON content`);
    }

    const data = await response.json();
    if (expectArray ? !Array.isArray(data) : (!data || Array.isArray(data) || typeof data !== 'object')) {
        throw new Error(`Report API /${endpoint} returned an unexpected data format`);
    }
    return data;
}

function reportErrorMarkup(error) {
    return `<div class="text-center">${escapeHtml(error.message || 'Không thể tải báo cáo')}</div>`;
}

function setReportError(tableBodyId, columnCount, error) {
    document.getElementById(tableBodyId).innerHTML =
        `<tr><td colspan="${columnCount}" class="text-center">${escapeHtml(error.message || 'Không thể tải báo cáo')}</td></tr>`;
}

/**
 * Format currency
 */
function formatCurrency(amount) {
    if (!amount) return '0 ₫';
    return new Intl.NumberFormat('vi-VN', {
        style: 'currency',
        currency: 'VND'
    }).format(amount);
}

function formatKnownCost(amount) {
    return amount === null || amount === undefined
        ? '<span class="number-unknown">Chưa xác định</span>'
        : formatCurrency(amount);
}

function profitClass(profit) {
    if (profit === null || profit === undefined) return 'number-unknown';
    return profit >= 0 ? 'number-profit' : 'number-loss';
}

/**
 * Format date
 */
function formatDate(dateString) {
    if (!dateString) return '-';
    const date = new Date(dateString);
    return new Intl.DateTimeFormat('vi-VN', {
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit'
    }).format(date);
}

/**
 * Get status badge
 */
function getStatusBadge(status) {
    const badges = {
        'PENDING': '<span class="status-badge pending">Chờ</span>',
        'CONFIRMED': '<span class="status-badge confirmed">Xác nhận</span>',
        'SHIPPED': '<span class="status-badge shipped">Giao</span>',
        'COMPLETED': '<span class="status-badge completed">Hoàn thành</span>',
        'CANCELLED': '<span class="status-badge" style="background: #f8d7da; color: #721c24;">Hủy</span>'
    };
    return badges[status] || status;
}

/**
 * Escape HTML
 */
function escapeHtml(text) {
    if (!text) return '';
    const map = {
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#039;'
    };
    return text.replace(/[&<>"']/g, m => map[m]);
}

/**
 * Show toast
 */
function showToast(message, type = 'info') {
    const toast = document.getElementById('toast');
    if (toast) {
        toast.textContent = message;
        toast.className = `toast ${type}`;
        
        setTimeout(() => {
            toast.classList.add('show');
        }, 100);
        
        setTimeout(() => {
            toast.classList.remove('show');
        }, 3100);
    }
}
