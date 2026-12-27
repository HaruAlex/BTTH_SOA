/**
 * ========================================
 * QUẢN LÝ SẢN PHẨM - HỆ THỐNG FRONTEND
 * ========================================
 * 
 * Tệp: public/products/products.js
 * Mục đích: Xử lý toàn bộ chức năng quản lý sản phẩm
 * 
 * Chức năng chính:
 * - Tải danh sách sản phẩm từ API
 * - Tạo/Sửa/Xóa sản phẩm
 * - Điều chỉnh tồn kho (nhập/xuất)
 * - Hiển thị/ẩn form modal
 * - Tìm kiếm và lọc dữ liệu
 * 
 * API kết nối: http://localhost:9002/api/products
 */

console.log('📄 products.js file is loading...');

// ============================================
// BIẾN TOÀN CỤC
// ============================================

// URL API của Dịch Vụ Sản Phẩm
const API_BASE_URL = 'http://localhost:9002/api/products';
console.log('✅ API_BASE_URL defined:', API_BASE_URL);

// Lưu ID sản phẩm đang được chỉnh sửa
let currentProductId = null;

// Trang hiện tại (cho phân trang trong tương lai)
let currentPage = 1;
let pageSize = 10;
let searchDebounce;

// ============================================
// KHỞI ĐỘNG - Chạy khi trang load
// ============================================

console.log('🚀 products.js loaded at', new Date().toLocaleTimeString());
console.log('📍 API_BASE_URL:', API_BASE_URL);

document.addEventListener('DOMContentLoaded', function() {
    console.log('✓ Hệ thống Quản Lý Sản Phẩm đã khởi động');
    
    // Tải danh sách sản phẩm ban đầu
    loadProducts();
    
    const searchInput = document.getElementById('searchInput');
    searchInput.addEventListener('input', function() {
        clearTimeout(searchDebounce);
        searchDebounce = setTimeout(loadProducts, 250);
    });
    searchInput.addEventListener('keydown', function(e) {
        if (e.key === 'Enter') {
            clearTimeout(searchDebounce);
            loadProducts();
        }
    });
});

/**
 * Tải danh sách sản phẩm từ API
 * - Lấy từ khóa tìm kiếm nếu có
 * - Gọi API Dịch Vụ Sản Phẩm
 * - Hiển thị kết quả trong bảng
 */
async function loadProducts() {
    console.log('🔄 Loading products...');
    try {
        // Lấy từ khóa tìm kiếm từ input
        const searchTerm = document.getElementById('searchInput').value.trim();
        
        // Xây dựng URL với tham số tìm kiếm
        const params = new URLSearchParams();
        if (searchTerm) params.set('search', searchTerm);
        const query = params.toString();
        const url = query ? `${API_BASE_URL}?${query}` : API_BASE_URL;
        
        console.log('📡 Fetching from:', url);
        
        // Gọi API với JWT token
        const response = await fetchWithAuth(url);
        console.log('✅ Response status:', response.status);
        if (!response.ok) {
            throw new Error(`Product Service returned ${response.status}`);
        }
        
        const products = await response.json();
        if (!Array.isArray(products)) {
            throw new Error('Product Service returned an invalid product list');
        }
        console.log('📦 Products received:', products.length);
        
        // Hiển thị dữ liệu
        displayProducts(products);
    } catch (error) {
        console.error('❌ Lỗi tải danh sách sản phẩm:', error);
        showToast('Không thể tải danh sách sản phẩm', 'error');
        document.getElementById('productsTableBody').innerHTML = 
            '<tr><td colspan="8" class="text-center">Lỗi: Không thể kết nối đến Dịch Vụ Sản Phẩm</td></tr>';
    }
}

function refreshProducts() {
    document.getElementById('searchInput').value = '';
    clearTimeout(searchDebounce);
    currentPage = 1;
    loadProducts();
}

/**
 * Hiển thị danh sách sản phẩm trong bảng
 * @param {Array} products - Mảng dữ liệu sản phẩm
 */
function displayProducts(products) {
    const tbody = document.getElementById('productsTableBody');
    
    // Kiểm tra có dữ liệu không
    if (!products || products.length === 0) {
        tbody.innerHTML = '<tr><td colspan="8" class="text-center">Không có sản phẩm</td></tr>';
        document.getElementById('paginationContainer').style.display = 'none';
        return;
    }
    
    // Xây dựng HTML cho mỗi hàng
    const rows = products.map(product => {
        // Xác định trạng thái tồn kho
        let statusHtml;
        if (product.stock > 10) {
            statusHtml = '<span class="status-badge status-active">Còn hàng</span>';
        } else if (product.stock > 0) {
            statusHtml = '<span class="status-badge status-warning">Sắp hết</span>';
        } else {
            statusHtml = '<span class="status-badge status-inactive">Hết hàng</span>';
        }
        
        // Trả về HTML của hàng
        return `
            <tr>
                <td>#${product.id}</td>
                <td>${escapeHtml(product.name)}</td>
                <td class="number-currency">${formatCurrency(product.price)}</td>
                <td class="number-currency">${formatCurrency(product.cost || 0)}</td>
                <td class="number-quantity">${product.stock}</td>
                <td>${statusHtml}</td>
                <td>${formatDate(product.createdAt)}</td>
                <td>
                    <div class="table-actions">
                        <button class="btn-action btn-edit" data-product-action="edit" data-product-id="${product.id}">
                            Sửa
                        </button>
                        <button class="btn-action btn-stock" data-product-action="stock" data-product-id="${product.id}" data-product-name="${escapeHtml(product.name)}" data-product-stock="${product.stock}">
                            Kho
                        </button>
                        <button class="btn-action btn-delete" data-product-action="delete" data-product-id="${product.id}">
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

document.getElementById('productsTableBody').addEventListener('click', function(event) {
    const button = event.target.closest('button[data-product-action]');
    if (!button) return;

    const productId = Number(button.dataset.productId);
    if (!Number.isInteger(productId) || productId <= 0) {
        console.error('Invalid product ID on product action button');
        return;
    }

    switch (button.dataset.productAction) {
        case 'edit':
            openEditProductModal(productId);
            break;
        case 'stock':
            openStockModal(productId, button.dataset.productName, Number(button.dataset.productStock));
            break;
        case 'delete':
            deleteProduct(productId);
            break;
        default:
            console.error('Unknown product action:', button.dataset.productAction);
    }
});

/**
 * Mở form modal thêm sản phẩm mới
 */
function openAddProductModal() {
    currentProductId = null;
    document.getElementById('modalTitle').textContent = 'Thêm sản phẩm mới';
    document.getElementById('productForm').reset();
    document.getElementById('productModal').classList.add('show');
}

/**
 * Mở form modal chỉnh sửa sản phẩm
 * @param {number} productId - ID sản phẩm cần sửa
 */
async function openEditProductModal(productId) {
    try {
        // Lấy thông tin sản phẩm từ API với JWT token
        const response = await fetchWithAuth(`${API_BASE_URL}/${productId}`);
        const product = await response.json();
        
        // Lưu ID sản phẩm đang sửa
        currentProductId = product.id;
        
        // Cập nhật tiêu đề form
        document.getElementById('modalTitle').textContent = 'Chỉnh sửa sản phẩm';
        
        // Điền dữ liệu vào form
        document.getElementById('productName').value = product.name;
        document.getElementById('productPrice').value = product.price;
        document.getElementById('productCost').value = product.cost;
        document.getElementById('productStock').value = product.stock;
        document.getElementById('productDescription').value = product.description || '';
        
        // Hiển thị modal
        document.getElementById('productModal').classList.add('show');
    } catch (error) {
        console.error('❌ Lỗi tải thông tin sản phẩm:', error);
        showToast('Không thể tải thông tin sản phẩm', 'error');
    }
}

/**
 * Đóng form modal sản phẩm
 */
function closeProductModal() {
    document.getElementById('productModal').classList.remove('show');
    document.getElementById('productForm').reset();
    currentProductId = null;
}

/**
 * Gửi form thêm/sửa sản phẩm
 * @param {Event} event - Sự kiện submit form
 */
async function submitProductForm(event) {
    event.preventDefault();
    
    // Lấy dữ liệu từ form
    const formData = {
        name: document.getElementById('productName').value.trim(),
        price: parseFloat(document.getElementById('productPrice').value),
        cost: parseFloat(document.getElementById('productCost').value),
        stock: parseInt(document.getElementById('productStock').value),
        description: document.getElementById('productDescription').value.trim()
    };
    
    // ============================================
    // VALIDATION - Kiểm tra dữ liệu
    // ============================================
    
    if (!formData.name) {
        showToast('Vui lòng nhập tên sản phẩm', 'warning');
        return;
    }
    if (formData.price < 0) {
        showToast('Giá không được âm', 'warning');
        return;
    }
    if (formData.cost < 0) {
        showToast('Chi phí không được âm', 'warning');
        return;
    }
    
    try {
        let response;
        
        if (currentProductId) {
            // ============================================
            // CẬP NHẬT - Sửa sản phẩm hiện có
            // ============================================
            response = await fetchWithAuth(`${API_BASE_URL}/${currentProductId}`, {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(formData)
            });
            if (response.ok) {
                showToast('✓ Cập nhật sản phẩm thành công', 'success');
            }
        } else {
            // ============================================
            // TẠO MỚI - Thêm sản phẩm mới
            // ============================================
            response = await fetchWithAuth(API_BASE_URL, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(formData)
            });
            if (response.ok) {
                showToast('✓ Thêm sản phẩm thành công', 'success');
            }
        }
        
        // Kiểm tra response có lỗi không
        if (!response.ok) {
            showToast('❌ Lỗi: ' + (await response.text()), 'error');
            return;
        }
        
        // Đóng modal và tải lại danh sách
        closeProductModal();
        loadProducts();
    } catch (error) {
        console.error('❌ Lỗi lưu sản phẩm:', error);
        showToast('Không thể lưu sản phẩm', 'error');
    }
}

/**
 * Mở form modal điều chỉnh tồn kho
 * @param {number} productId - ID sản phẩm
 * @param {string} productName - Tên sản phẩm
 * @param {number} currentStock - Tồn kho hiện tại
 */
function openStockModal(productId, productName, currentStock) {
    currentProductId = productId;
    document.getElementById('stockProductName').value = productName;
    document.getElementById('currentStock').value = currentStock;
    document.getElementById('adjustQuantity').value = '';
    document.getElementById('adjustReason').value = '';
    document.getElementById('adjustType').value = 'INCREASE';
    
    document.getElementById('stockModal').classList.add('show');
}

/**
 * Đóng form modal điều chỉnh tồn kho
 */
function closeStockModal() {
    document.getElementById('stockModal').classList.remove('show');
    currentProductId = null;
}

/**
 * Gửi form điều chỉnh tồn kho (nhập/xuất)
 * @param {Event} event - Sự kiện submit form
 */
async function submitStockAdjustment(event) {
    event.preventDefault();
    
    // Lấy loại điều chỉnh (INCREASE/DECREASE)
    const adjustType = document.getElementById('adjustType').value;
    
    // Lấy số lượng điều chỉnh
    const quantity = parseInt(document.getElementById('adjustQuantity').value);
    
    // Validation
    if (quantity <= 0) {
        showToast('Vui lòng nhập số lượng lớn hơn 0', 'warning');
        return;
    }
    
    try {
        // ============================================
        // ĐIỀU CHỈNH TỒN KHO
        // ============================================
        
        // Xây dựng endpoint theo loại điều chỉnh
        const endpoint = adjustType === 'INCREASE' 
            ? `${API_BASE_URL}/${currentProductId}/increase-stock`
            : `${API_BASE_URL}/${currentProductId}/decrease-stock`;
        
        // Gọi API với JWT token
        const response = await fetchWithAuth(endpoint, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ quantity: quantity })
        });
        
        // Kiểm tra kết quả
        if (response.ok) {
            const action = adjustType === 'INCREASE' ? 'Nhập' : 'Xuất';
            showToast(`✓ ${action} kho thành công`, 'success');
            closeStockModal();
            loadProducts();
        } else {
            showToast('❌ Lỗi: ' + (await response.text()), 'error');
        }
    } catch (error) {
        console.error('❌ Lỗi điều chỉnh tồn kho:', error);
        showToast('Không thể điều chỉnh tồn kho', 'error');
    }
}

/**
 * Xóa sản phẩm (yêu cầu xác nhận trước)
 * @param {number} productId - ID sản phẩm cần xóa
 */
async function deleteProduct(productId) {
    // Yêu cầu xác nhận trước khi xóa
    if (!confirm('Bạn có chắc chắn muốn xóa sản phẩm này?')) {
        return;
    }
    
    try {
        // ============================================
        // XÓA SẢN PHẨM
        // ============================================
        
        const response = await fetchWithAuth(`${API_BASE_URL}/${productId}`, {
            method: 'DELETE'
        });
        
        // Kiểm tra kết quả
        if (response.ok) {
            showToast('✓ Xóa sản phẩm thành công', 'success');
            loadProducts();
        } else {
            showToast('❌ Lỗi: ' + (await response.text()), 'error');
        }
    } catch (error) {
        console.error('❌ Lỗi xóa sản phẩm:', error);
        showToast('Không thể xóa sản phẩm', 'error');
    }
}

/**
 * Trang trước (cho phân trang trong tương lai)
 */
function previousPage() {
    if (currentPage > 1) {
        currentPage--;
        loadProducts();
    }
}

/**
 * Trang tiếp theo (cho phân trang trong tương lai)
 */
function nextPage() {
    currentPage++;
    loadProducts();
}

// ============================================
// HÀM TIỆN ÍCH - FORMATTING & DISPLAY
// ============================================

/**
 * Format số tiền thành tiền tệ Việt Nam (Đồng)
 * @param {number} amount - Số tiền
 * @returns {string} Tiền tệ được format (ví dụ: 50,000 ₫)
 */
function formatCurrency(amount) {
    if (!amount) return '0 ₫';
    return new Intl.NumberFormat('vi-VN', {
        style: 'currency',
        currency: 'VND'
    }).format(amount);
}

/**
 * Format ngày tháng theo tiếng Việt
 * @param {string} dateString - Chuỗi ngày (ISO format)
 * @returns {string} Ngày được format (ví dụ: 23/11/2024 14:30)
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
 * Escape HTML để phòng chống XSS (Cross-Site Scripting)
 * @param {string} text - Text cần escape
 * @returns {string} Text đã escape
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
 * Hiển thị thông báo toast (tự động ẩn sau 3s)
 * @param {string} message - Nội dung thông báo
 * @param {string} type - Loại: 'success', 'error', 'warning', 'info'
 */
function showToast(message, type = 'info') {
    const toast = document.getElementById('toast');
    if (toast) {
        toast.textContent = message;
        toast.className = `toast ${type}`;
        
        // Hiệu ứng hiện toàn
        setTimeout(() => {
            toast.classList.add('show');
        }, 100);
        
        // Hiệu ứng ẩn toàn (sau 3 giây)
        setTimeout(() => {
            toast.classList.remove('show');
        }, 3100);
    }
}
