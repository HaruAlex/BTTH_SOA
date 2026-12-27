/**
 * Report Management System - Frontend JavaScript
 */

const API_BASE_URL = '/api/reports';

document.addEventListener('DOMContentLoaded', function() {
    console.log('Report Management System initialized');
    loadDashboard();
});

/**
 * Chuyển tab báo cáo
 */
function switchTab(tabName) {
    // Ẩn tất cả tab content
    document.querySelectorAll('.tab-content').forEach(tab => {
        tab.classList.remove('active');
    });
    
    // Bỏ active từ tất cả buttons
    document.querySelectorAll('.tab-btn').forEach(btn => {
        btn.classList.remove('active');
    });
    
    // Hiển thị tab được chọn
    document.getElementById(tabName).classList.add('active');
    
    // Active button được chọn
    event.target.closest('.tab-btn').classList.add('active');
    
    // Load dữ liệu cho tab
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
 * Load Dashboard
 */
async function loadDashboard() {
    try {
        const response = await fetch(`${API_BASE_URL}/dashboard`);
        const data = await response.json();
        
        const dashboard = `
            <div class="dashboard-card">
                <div class="card-icon"><i class="fas fa-box"></i></div>
                <div class="dashboard-card-title">Tổng sản phẩm</div>
                <div class="dashboard-card-value">${data.totalProducts || 0}</div>
                <div class="dashboard-card-subtitle">Sản phẩm trong hệ thống</div>
            </div>

            <div class="dashboard-card">
                <div class="card-icon"><i class="fas fa-shopping-cart"></i></div>
                <div class="dashboard-card-title">Tổng đơn hàng</div>
                <div class="dashboard-card-value">${data.totalOrders || 0}</div>
                <div class="dashboard-card-subtitle">Đơn hàng toàn hệ thống</div>
            </div>

            <div class="dashboard-card">
                <div class="card-icon"><i class="fas fa-check-circle"></i></div>
                <div class="dashboard-card-title">Đơn hoàn thành</div>
                <div class="dashboard-card-value">${data.completedOrders || 0}</div>
                <div class="dashboard-card-subtitle">Đơn hàng đã giao</div>
            </div>

            <div class="dashboard-card">
                <div class="card-icon"><i class="fas fa-clock"></i></div>
                <div class="dashboard-card-title">Đơn chờ xử lý</div>
                <div class="dashboard-card-value">${data.pendingOrders || 0}</div>
                <div class="dashboard-card-subtitle">Đơn hàng chờ</div>
            </div>

            <div class="dashboard-card">
                <div class="card-icon"><i class="fas fa-dollar-sign"></i></div>
                <div class="dashboard-card-title">Doanh thu</div>
                <div class="dashboard-card-value number-currency">${formatCurrency(data.totalRevenue)}</div>
                <div class="dashboard-card-subtitle">Tổng doanh thu</div>
            </div>

            <div class="dashboard-card">
                <div class="card-icon"><i class="fas fa-warehouse"></i></div>
                <div class="dashboard-card-title">Hàng bán được</div>
                <div class="dashboard-card-value">${data.totalItemsSold || 0}</div>
                <div class="dashboard-card-subtitle">Số lượng bán được</div>
            </div>

            <div class="dashboard-card">
                <div class="card-icon"><i class="fas fa-dollar-sign"></i></div>
                <div class="dashboard-card-title">Giá trị tồn kho</div>
                <div class="dashboard-card-value number-currency">${formatCurrency(data.totalInventoryValue)}</div>
                <div class="dashboard-card-subtitle">Giá trị hàng tồn</div>
            </div>

            <div class="dashboard-card">
                <div class="card-icon"><i class="fas fa-chart-line"></i></div>
                <div class="dashboard-card-title">Giá trị trung bình</div>
                <div class="dashboard-card-value number-currency">${formatCurrency(data.averageOrderValue)}</div>
                <div class="dashboard-card-subtitle">Giá trị đơn trung bình</div>
            </div>
        `;
        
        document.getElementById('dashboardCards').innerHTML = dashboard;
        
    } catch (error) {
        console.error('Error loading dashboard:', error);
        showToast('Không thể tải dashboard', 'error');
    }
}

/**
 * Load Product Report
 */
async function loadProductReport() {
    try {
        const response = await fetch(`${API_BASE_URL}/products`);
        const data = await response.json();
        
        const rows = data.map(product => `
            <tr>
                <td>#${product.productId}</td>
                <td>${escapeHtml(product.productName)}</td>
                <td>${product.unitsSold || 0}</td>
                <td class="number-currency">${formatCurrency(product.totalRevenue)}</td>
                <td class="number-currency">${formatCurrency(product.totalCost)}</td>
                <td class="${product.profit >= 0 ? 'number-profit' : 'number-loss'}">${formatCurrency(product.profit)}</td>
            </tr>
        `).join('');
        
        document.getElementById('productTableBody').innerHTML = rows || '<tr><td colspan="6" class="text-center">Không có dữ liệu</td></tr>';
        
    } catch (error) {
        console.error('Error loading product report:', error);
        showToast('Không thể tải báo cáo sản phẩm', 'error');
    }
}

/**
 * Load Order Report
 */
async function loadOrderReport() {
    try {
        const response = await fetch(`${API_BASE_URL}/orders`);
        const data = await response.json();
        
        const rows = data.map(order => `
            <tr>
                <td>#${order.orderId}</td>
                <td>${escapeHtml(order.customerName)}</td>
                <td>${order.itemCount}</td>
                <td class="number-currency">${formatCurrency(order.totalAmount)}</td>
                <td class="number-currency">-</td>
                <td class="number-currency">-</td>
                <td>${getStatusBadge(order.status)}</td>
                <td>${formatDate(order.createdAt)}</td>
            </tr>
        `).join('');
        
        document.getElementById('orderTableBody').innerHTML = rows || '<tr><td colspan="8" class="text-center">Không có dữ liệu</td></tr>';
        
    } catch (error) {
        console.error('Error loading order report:', error);
        showToast('Không thể tải báo cáo đơn hàng', 'error');
    }
}

/**
 * Load Revenue Report
 */
async function loadRevenueReport() {
    try {
        const response = await fetch(`${API_BASE_URL}/revenue`);
        const data = await response.json();
        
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
        showToast('Không thể tải báo cáo doanh thu', 'error');
    }
}

/**
 * Load Profit Report
 */
async function loadProfitReport() {
    try {
        const response = await fetch(`${API_BASE_URL}/profit`);
        const data = await response.json();
        
        const rows = data.map(product => {
            const margin = product.totalRevenue > 0 
                ? ((parseFloat(product.profit) / parseFloat(product.totalRevenue)) * 100).toFixed(2)
                : 0;
            
            return `
                <tr>
                    <td>#${product.productId}</td>
                    <td>${escapeHtml(product.productName)}</td>
                    <td class="number-currency">${formatCurrency(product.totalRevenue)}</td>
                    <td class="number-currency">${formatCurrency(product.totalCost)}</td>
                    <td class="${product.profit >= 0 ? 'number-profit' : 'number-loss'}">${formatCurrency(product.profit)}</td>
                    <td>${margin}%</td>
                </tr>
            `;
        }).join('');
        
        document.getElementById('profitTableBody').innerHTML = rows || '<tr><td colspan="6" class="text-center">Không có dữ liệu</td></tr>';
        
    } catch (error) {
        console.error('Error loading profit report:', error);
        showToast('Không thể tải báo cáo lợi nhuận', 'error');
    }
}

/**
 * Load Inventory Report
 */
async function loadInventoryReport() {
    try {
        const response = await fetch(`${API_BASE_URL}/inventory`);
        const data = await response.json();
        
        const rows = data.map(product => {
            let status = '<span class="status-badge" style="background: #d4edda; color: #155724;">Có hàng</span>';
            if (product.currentStock === 0) {
                status = '<span class="status-badge" style="background: #f8d7da; color: #721c24;">Hết hàng</span>';
            } else if (product.currentStock < 10) {
                status = '<span class="status-badge" style="background: #fff3cd; color: #856404;">Sắp hết</span>';
            }
            
            return `
                <tr>
                    <td>#${product.productId}</td>
                    <td>${escapeHtml(product.productName)}</td>
                    <td>${product.currentStock}</td>
                    <td>${product.unitsSold}</td>
                    <td>${status}</td>
                </tr>
            `;
        }).join('');
        
        document.getElementById('inventoryTableBody').innerHTML = rows || '<tr><td colspan="5" class="text-center">Không có dữ liệu</td></tr>';
        
    } catch (error) {
        console.error('Error loading inventory report:', error);
        showToast('Không thể tải báo cáo tồn kho', 'error');
    }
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
