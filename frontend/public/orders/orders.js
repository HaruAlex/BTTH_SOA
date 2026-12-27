/**
 * ========================================
 * QUẢN LÝ ĐƠN HÀNG - HỆ THỐNG FRONTEND
 * ========================================
 * 
 * Tệp: public/orders/orders.js
 * Mục đích: Xử lý toàn bộ chức năng quản lý đơn hàng
 * 
 * Chức năng chính:
 * - Tải danh sách đơn hàng từ API
 * - Tạo đơn hàng mới với nhiều sản phẩm
 * - Kiểm tra tồn kho tự động
 * - Xem chi tiết đơn hàng
 * - Cập nhật trạng thái đơn hàng
 * - Xóa đơn hàng
 * 
 * API kết nối: 
 * - Dịch Vụ Đơn Hàng: http://localhost:9003/api/orders
 * - Dịch Vụ Sản Phẩm: http://localhost:9002/api/products
 */

// ============================================
// BIẾN TOÀN CỤC
// ============================================

console.log('📄 orders.js loading...');

// URL API của Dịch Vụ Đơn Hàng
const API_BASE_URL = 'http://localhost:9003/api/orders';
console.log('✅ Order API_BASE_URL:', API_BASE_URL);

// URL API của Dịch Vụ Sản Phẩm (để lấy danh sách sản phẩm)
const PRODUCT_API_URL = 'http://localhost:9002/api/products';
console.log('✅ Product PRODUCT_API_URL:', PRODUCT_API_URL);

// Lưu ID đơn hàng đang xem chi tiết
let currentOrderId = null;

// Danh sách sản phẩm có sẵn (lấy từ API khi tải trang)
let availableProducts = [];

// Đếm số dòng sản phẩm trong form tạo đơn
let orderItemCount = 0;
let searchDebounce;

// ============================================
// KHỞI ĐỘNG - Chạy khi trang load
// ============================================

document.addEventListener('DOMContentLoaded', function() {
    console.log('✓ Hệ thống Quản Lý Đơn Hàng đã khởi động');
    console.log('📍 Order API_BASE_URL:', API_BASE_URL);
    console.log('📍 Product PRODUCT_API_URL:', PRODUCT_API_URL);
    
    // Check if loadOrders is defined
    console.log('🔍 typeof loadOrders:', typeof loadOrders);
    console.log('🔍 typeof window.loadOrders:', typeof window.loadOrders);
    
    // Tải danh sách đơn hàng ban đầu
    console.log('🚀 Calling loadOrders() now...');
    loadOrders();
    
    // Tải danh sách sản phẩm cho dropdown trong form tạo đơn
    loadAvailableProducts();
    
    // Search as the user types, while retaining Enter-key submission.
    const searchInput = document.getElementById('searchInput');
    if (searchInput) {
        searchInput.addEventListener('input', function() {
            clearTimeout(searchDebounce);
            searchDebounce = setTimeout(loadOrders, 250);
        });
        searchInput.addEventListener('keydown', function(e) {
            if (e.key === 'Enter') {
                clearTimeout(searchDebounce);
                console.log('🔍 Search triggered by Enter key');
                loadOrders();
            }
        });
        console.log('✅ Search input event listener added');
    } else {
        console.error('❌ searchInput element not found!');
    }
});

/**
 * Tải danh sách đơn hàng từ API
 * - Hỗ trợ tìm kiếm theo khách hàng
 * - Hỗ trợ lọc theo trạng thái
 */
async function loadOrders() {
    console.log('🔄 Loading orders...');
    try {
        // Lấy từ khóa tìm kiếm
        const searchTerm = document.getElementById('searchInput').value;
        console.log('🔍 Search term:', searchTerm);
        
        // Lấy bộ lọc trạng thái
        const statusFilter = document.getElementById('statusFilter').value;
        console.log('📊 Status filter:', statusFilter);
        
        // Xây dựng URL với các tham số
        const params = new URLSearchParams();
        if (searchTerm.trim()) params.set('search', searchTerm.trim());
        if (statusFilter) params.set('status', statusFilter);
        const query = params.toString();
        const url = query ? `${API_BASE_URL}?${query}` : API_BASE_URL;
        
        console.log('📡 Fetching from:', url);
        
        // Gọi API
        const response = await fetchWithAuth(url);
        console.log('✅ Response status:', response.status);
        if (!response.ok) {
            throw new Error(`Order Service returned ${response.status}`);
        }
        
        const orders = await response.json();
        console.log('📦 Orders received:', orders.length);
        
        // Hiển thị kết quả
        displayOrders(orders);
    } catch (error) {
        console.error('❌ Lỗi tải danh sách đơn hàng:', error);
        showToast('Không thể tải danh sách đơn hàng', 'error');
        document.getElementById('ordersTableBody').innerHTML = 
            '<tr><td colspan="7" class="text-center">Lỗi: Không thể kết nối đến Dịch Vụ Đơn Hàng</td></tr>';
    }
}

/**
 * Tải danh sách sản phẩm từ Dịch Vụ Sản Phẩm
 * Dùng cho dropdown khi tạo đơn hàng
 */
async function loadAvailableProducts() {
    try {
        // Gọi API Dịch Vụ Sản Phẩm
        const response = await fetchWithAuth(PRODUCT_API_URL);
        availableProducts = await response.json();
    } catch (error) {
        console.error('❌ Lỗi tải danh sách sản phẩm:', error);
        showToast('Không thể tải danh sách sản phẩm', 'error');
    }
}

function refreshOrders() {
    document.getElementById('searchInput').value = '';
    document.getElementById('statusFilter').value = '';
    clearTimeout(searchDebounce);
    loadOrders();
}

/**
 * Hiển thị danh sách đơn hàng trong bảng
 * @param {Array} orders - Mảng dữ liệu đơn hàng
 */
function displayOrders(orders) {
    const tbody = document.getElementById('ordersTableBody');
    
    // Kiểm tra có dữ liệu không
    if (!orders || orders.length === 0) {
        tbody.innerHTML = '<tr><td colspan="7" class="text-center">Không có đơn hàng</td></tr>';
        return;
    }
    
    // Xây dựng HTML cho mỗi hàng
    const rows = orders.map(order => {
        // Lấy badge trạng thái
        const statusBadge = getStatusBadge(order.status);
        
        // Trả về HTML của hàng
        return `
            <tr>
                <td>#${order.id}</td>
                <td>${escapeHtml(order.customerName)}</td>
                <td class="number-quantity">${order.orderItems ? order.orderItems.length : 0}</td>
                <td class="number-currency">${formatCurrency(order.totalAmount)}</td>
                <td>${statusBadge}</td>
                <td>${formatDate(order.createdAt)}</td>
                <td>
                    <div class="table-actions">
                        <button class="btn-action btn-view" onclick="viewOrderDetails(${order.id})">
                            Xem
                        </button>
                        <button class="btn-action btn-delete" onclick="deleteOrder(${order.id})">
                            Xóa
                        </button>
                    </div>
                </td>
            </tr>
        `;
    }).join('');
    
    // Gán HTML vào bảng
    tbody.innerHTML = rows;
}

/**
 * Mở form modal tạo đơn hàng mới
 * - Reset form về trạng thái ban đầu
 * - Thêm một dòng sản phẩm rỗng
 * - Hiển thị modal
 */
function openAddOrderModal() {
    currentOrderId = null;
    document.getElementById('orderForm').reset();
    document.getElementById('orderItemsContainer').innerHTML = '';
    orderItemCount = 0;
    addOrderItem(); // Thêm dòng sản phẩm đầu tiên
    document.getElementById('orderModal').classList.add('show');
}

/**
 * Close Order Modal
 */
function closeOrderModal() {
    document.getElementById('orderModal').classList.remove('show');
    document.getElementById('orderForm').reset();
    currentOrderId = null;
}

/**
 * Add order item row
 */
function addOrderItem() {
    const container = document.getElementById('orderItemsContainer');
    orderItemCount++;
    
    const itemHtml = `
        <div class="order-item" id="item-${orderItemCount}">
            <select class="product-select" onchange="updateItemPrice(this)" required>
                <option value="">-- Chọn sản phẩm --</option>
                ${availableProducts.map(p => `
                    <option value="${p.id}" data-price="${p.price}" data-name="${escapeHtml(p.name)}" data-stock="${p.stock}">
                        ${escapeHtml(p.name)} (Tồn: ${p.stock})
                    </option>
                `).join('')}
            </select>
            <input type="number" class="item-quantity" min="1" value="1" onchange="updateItemPrice(this)">
            <input type="text" class="item-price" readonly>
            <button type="button" class="btn-remove-item" onclick="removeOrderItem(this)">
                Xóa
            </button>
        </div>
    `;
    
    container.insertAdjacentHTML('beforeend', itemHtml);
}

/**
 * Remove order item
 */
function removeOrderItem(btn) {
    const item = btn.closest('.order-item');
    if (document.querySelectorAll('.order-item').length > 1) {
        item.remove();
        calculateTotal();
    } else {
        showToast('Phải có ít nhất một sản phẩm trong đơn hàng', 'warning');
    }
}

/**
 * Update item price when product or quantity changes
 */
function updateItemPrice(element) {
    const item = element.closest('.order-item');
    const select = item.querySelector('.product-select');
    const quantity = item.querySelector('.item-quantity');
    const priceInput = item.querySelector('.item-price');
    
    if (select.value) {
        const option = select.options[select.selectedIndex];
        const price = parseFloat(option.dataset.price) || 0;
        const qty = parseInt(quantity.value) || 1;
        const total = price * qty;
        
        // Check stock
        const stock = parseInt(option.dataset.stock);
        if (qty > stock) {
            showToast(`Tồn kho chỉ còn ${stock}, vui lòng giảm số lượng`, 'warning');
            quantity.value = stock;
        }
        
        priceInput.value = formatCurrency(total);
    } else {
        priceInput.value = '';
    }
    
    calculateTotal();
}

/**
 * Calculate total amount
 */
function calculateTotal() {
    let total = 0;
    document.querySelectorAll('.order-item').forEach(item => {
        const select = item.querySelector('.product-select');
        const quantity = item.querySelector('.item-quantity');
        
        if (select.value) {
            const option = select.options[select.selectedIndex];
            const price = parseFloat(option.dataset.price) || 0;
            const qty = parseInt(quantity.value) || 1;
            total += price * qty;
        }
    });
    
    document.getElementById('totalAmount').textContent = formatCurrency(total);
}

/**
 * Submit Order Form
 */
async function submitOrderForm(event) {
    event.preventDefault();
    
    const customerName = document.getElementById('customerName').value.trim();
    if (!customerName) {
        showToast('Vui lòng nhập tên khách hàng', 'warning');
        return;
    }
    
    // Collect order items
    const orderItems = [];
    document.querySelectorAll('.order-item').forEach(item => {
        const select = item.querySelector('.product-select');
        const quantity = item.querySelector('.item-quantity');
        
        if (select.value) {
            const option = select.options[select.selectedIndex];
            orderItems.push({
                productId: parseInt(select.value),
                quantity: parseInt(quantity.value)
            });
        }
    });
    
    if (orderItems.length === 0) {
        showToast('Vui lòng chọn ít nhất một sản phẩm', 'warning');
        return;
    }
    
    const orderData = {
        customerName: customerName,
        customerEmail: document.getElementById('customerEmail').value.trim(),
        customerPhone: document.getElementById('customerPhone').value.trim(),
        customerAddress: document.getElementById('customerAddress').value.trim(),
        items: orderItems  // ← Fix: đổi từ orderItems thành items
    };
    
    console.log('📤 Sending order data:', orderData);
    
    try {
        const response = await fetchWithAuth(API_BASE_URL, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(orderData)
        });
        
        console.log('📥 Response status:', response.status);
        
        if (response.ok) {
            showToast('Tạo đơn hàng thành công', 'success');
            closeOrderModal();
            loadOrders();
        } else {
            const error = await response.text();
            console.error('❌ Server error:', error);
            showToast('Lỗi: ' + error, 'error');
        }
    } catch (error) {
        console.error('❌ Error creating order:', error);
        showToast('Không thể tạo đơn hàng', 'error');
    }
}

/**
 * View Order Details
 */
async function viewOrderDetails(orderId) {
    try {
        const response = await fetchWithAuth(`${API_BASE_URL}/${orderId}`);
        const order = await response.json();
        
        currentOrderId = order.id;
        
        let detailsHtml = `
            <div class="detail-section">
                <h4>Thông tin đơn hàng</h4>
                <div class="detail-row">
                    <div class="detail-label">Mã đơn hàng:</div>
                    <div class="detail-value">#${order.id}</div>
                </div>
                <div class="detail-row">
                    <div class="detail-label">Khách hàng:</div>
                    <div class="detail-value">${escapeHtml(order.customerName)}</div>
                </div>
                <div class="detail-row">
                    <div class="detail-label">Email:</div>
                    <div class="detail-value">${escapeHtml(order.customerEmail || '-')}</div>
                </div>
                <div class="detail-row">
                    <div class="detail-label">Số điện thoại:</div>
                    <div class="detail-value">${escapeHtml(order.customerPhone || '-')}</div>
                </div>
                <div class="detail-row">
                    <div class="detail-label">Địa chỉ:</div>
                    <div class="detail-value">${escapeHtml(order.customerAddress || '-')}</div>
                </div>
                <div class="detail-row">
                    <div class="detail-label">Trạng thái:</div>
                    <div class="detail-value">${getStatusBadge(order.status)}</div>
                </div>
                <div class="detail-row">
                    <div class="detail-label">Ngày tạo:</div>
                    <div class="detail-value">${formatDate(order.createdAt)}</div>
                </div>
            </div>

            <div class="detail-section">
                <h4>Chi tiết sản phẩm</h4>
                <div class="detail-items">
                    ${order.orderItems && order.orderItems.length > 0 
                        ? order.orderItems.map((item, idx) => `
                            <div class="detail-item-row">
                                <div class="detail-item-name">${idx + 1}. ${escapeHtml(item.productName)}</div>
                                <div class="detail-item-qty">${item.quantity}</div>
                                <div class="detail-item-price">${formatCurrency(item.unitPrice * item.quantity)}</div>
                            </div>
                        `).join('')
                        : '<p>Không có sản phẩm trong đơn</p>'
                    }
                </div>
            </div>

            <div class="detail-section">
                <div class="detail-row">
                    <div class="detail-label"><strong>Tổng cộng:</strong></div>
                    <div class="detail-value"><strong>${formatCurrency(order.totalAmount)}</strong></div>
                </div>
            </div>
        `;
        
        document.getElementById('orderDetailsContent').innerHTML = detailsHtml;
        document.getElementById('detailsTitle').textContent = `Chi tiết đơn hàng #${order.id}`;
        document.getElementById('statusUpdate').value = order.status;
        document.getElementById('detailsModal').classList.add('show');
    } catch (error) {
        console.error('Error loading order details:', error);
        showToast('Không thể tải chi tiết đơn hàng', 'error');
    }
}

/**
 * Close Details Modal
 */
function closeDetailsModal() {
    document.getElementById('detailsModal').classList.remove('show');
    currentOrderId = null;
}

/**
 * Update Order Status
 */
async function updateOrderStatus() {
    const newStatus = document.getElementById('statusUpdate').value;
    
    if (!newStatus) {
        showToast('Vui lòng chọn trạng thái mới', 'warning');
        return;
    }
    
    try {
        const response = await fetchWithAuth(`${API_BASE_URL}/${currentOrderId}/status`, {
            method: 'PATCH',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ status: newStatus })
        });
        
        if (response.ok) {
            showToast('Cập nhật trạng thái thành công', 'success');
            closeDetailsModal();
            loadOrders();
        } else {
            showToast('Lỗi: ' + (await response.text()), 'error');
        }
    } catch (error) {
        console.error('Error updating status:', error);
        showToast('Không thể cập nhật trạng thái', 'error');
    }
}

/**
 * Delete Order
 */
async function deleteOrder(orderId) {
    if (!confirm('Bạn có chắc chắn muốn xóa đơn hàng này?')) {
        return;
    }
    
    try {
        const response = await fetchWithAuth(`${API_BASE_URL}/${orderId}`, {
            method: 'DELETE'
        });
        
        if (response.ok) {
            showToast('Xóa đơn hàng thành công', 'success');
            loadOrders();
        } else {
            showToast('Lỗi: ' + (await response.text()), 'error');
        }
    } catch (error) {
        console.error('Error deleting order:', error);
        showToast('Không thể xóa đơn hàng', 'error');
    }
}

/**
 * Get status badge
 */
function getStatusBadge(status) {
    const badges = {
        'PENDING': '<span class="status-badge status-pending">Chờ xử lý</span>',
        'CONFIRMED': '<span class="status-badge status-confirmed">Đã xác nhận</span>',
        'SHIPPED': '<span class="status-badge status-shipped">Đang giao</span>',
        'COMPLETED': '<span class="status-badge status-completed">Hoàn thành</span>',
        'CANCELLED': '<span class="status-badge status-cancelled">Đã hủy</span>'
    };
    return badges[status] || status;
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
 * Show toast notification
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

// Export functions to global scope
if (typeof window !== 'undefined') {
    window.loadOrders = loadOrders;
    window.refreshOrders = refreshOrders;
    window.loadAvailableProducts = loadAvailableProducts;
    window.openAddOrderModal = openAddOrderModal;
    window.closeOrderModal = closeOrderModal;
    window.addOrderItem = addOrderItem;
    window.removeOrderItem = removeOrderItem;
    window.updateItemPrice = updateItemPrice;
    window.submitOrderForm = submitOrderForm;
    window.viewOrderDetails = viewOrderDetails;
    window.closeDetailsModal = closeDetailsModal;
    window.updateOrderStatus = updateOrderStatus;
    window.deleteOrder = deleteOrder;
    window.showToast = showToast;
    
    console.log('? All order functions exported to window');
}
