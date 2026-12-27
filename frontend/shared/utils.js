/**
 * Shared Utilities cho tất cả Services
 */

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

/**
 * API Base URLs
 */
const API_URLS = {
    PRODUCTS: 'http://localhost:9006/api/products',
    ORDERS: 'http://localhost:9005/api/orders',
    REPORTS: 'http://localhost:9007/api/reports'
};

/**
 * Get service health
 */
async function checkServiceHealth(serviceUrl) {
    try {
        const response = await fetch(`${serviceUrl}/health`);
        return response.ok;
    } catch (error) {
        return false;
    }
}
