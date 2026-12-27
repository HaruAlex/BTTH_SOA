/**
 * Authentication Utility Module
 * Quản lý JWT token và kiểm tra quyền truy cập
 */

const AUTH_API_BASE = 'http://localhost:9001';

/**
 * Kiểm tra xem người dùng đã đăng nhập chưa
 * Nếu chưa đăng nhập, chuyển hướng về trang login
 * @returns {string|null} JWT token nếu đã đăng nhập, null nếu chưa
 */
function checkAuth() {
    const token = localStorage.getItem('jwt_token');
    
    if (!token) {
        window.location.href = '/login.html';
        return null;
    }
    
    return token;
}

/**
 * Lấy JWT token từ localStorage
 * @returns {string|null} JWT token hoặc null
 */
function getToken() {
    return localStorage.getItem('jwt_token');
}

/**
 * Lấy username từ localStorage
 * @returns {string|null} Username hoặc null
 */
function getUsername() {
    return localStorage.getItem('username');
}

/**
 * Đăng xuất - xóa token và chuyển về trang login
 */
function logout() {
    localStorage.removeItem('jwt_token');
    localStorage.removeItem('username');
    window.location.href = '/login.html';
}

/**
 * Fetch API có kèm JWT token trong Authorization header
 * Tự động xử lý lỗi 401 (Unauthorized) và chuyển về trang login
 * 
 * @param {string} url - URL cần gọi
 * @param {Object} options - Fetch options (method, headers, body, etc.)
 * @returns {Promise<Response>} Response object
 */
async function fetchWithAuth(url, options = {}) {
    const token = getToken();
    
    if (!token) {
        window.location.href = '/login.html';
        throw new Error('No authentication token found');
    }

    // Merge headers với Authorization header
    const headers = {
        'Content-Type': 'application/json',
        'Authorization': `Bearer ${token}`,
        ...(options.headers || {})
    };

    const fetchOptions = {
        ...options,
        headers
    };

    try {
        const response = await fetch(url, fetchOptions);

        // Nếu 401 Unauthorized, token hết hạn hoặc không hợp lệ
        if (response.status === 401) {
            console.warn('Token expired or invalid, redirecting to login');
            if (getToken() === token) {
                logout();
            }
            throw new Error('Authentication failed');
        }

        return response;
    } catch (error) {
        // Nếu lỗi mạng hoặc server không phản hồi
        if (error.message === 'Authentication failed') {
            throw error;
        }
        
        console.error('Fetch error:', error);
        throw error;
    }
}

/**
 * Hiển thị thông tin người dùng đã đăng nhập trong header
 * Thêm nút logout
 */
function displayUserInfo() {
    const username = getUsername();
    
    if (username) {
        const header = document.querySelector('.header-content') ||
                      document.querySelector('header') ||
                      document.querySelector('nav');
        
        if (header) {
            const userInfo = document.createElement('div');
            userInfo.className = 'user-info';

            const userLabel = document.createElement('span');
            userLabel.className = 'user-name';
            userLabel.textContent = username;

            const logoutButton = document.createElement('button');
            logoutButton.type = 'button';
            logoutButton.className = 'btn-logout';
            logoutButton.textContent = 'Đăng xuất';
            logoutButton.addEventListener('click', logout);

            userInfo.append(userLabel, logoutButton);
            header.append(userInfo);
        }
    }
}

/**
 * Xác thực token với Auth Service
 * @returns {Promise<boolean>} true nếu token hợp lệ, false nếu không
 */
async function verifyToken() {
    const token = getToken();
    
    if (!token) {
        return false;
    }

    try {
        const response = await fetch(`${AUTH_API_BASE}/api/auth/verify`, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                'Authorization': `Bearer ${token}`
            }
        });

        if (response.status === 401) {
            return false;
        }

        if (!response.ok) {
            throw new Error(`Token verification failed with status ${response.status}`);
        }

        const data = await response.json();
        return data.success === true || data.valid === true;
    } catch (error) {
        console.error('Token verification error:', error);
        throw error;
    }
}

/**
 * Khởi tạo authentication khi trang load
 * Tự động kiểm tra đăng nhập và hiển thị user info
 */
function initAuth() {
    // Kiểm tra đăng nhập (nếu chưa sẽ redirect)
    const token = checkAuth();
    
    if (token) {
        // Hiển thị thông tin user
        displayUserInfo();
        
        // Remove invalid or revoked credentials, but keep the session on network errors.
        verifyToken().then(valid => {
            if (!valid && getToken() === token) {
                return logout();
            }
        }).catch(error => {
            console.error('Could not verify the current session:', error);
        });
    }
    
    // Highlight navigation link hiện tại
    highlightCurrentNav();
}

/**
 * Highlight navigation link của trang hiện tại
 */
function highlightCurrentNav() {
    const currentPath = window.location.pathname;
    
    document.querySelectorAll('.nav-link').forEach(link => {
        const href = link.getAttribute('href');
        
        if (href === currentPath || (href === '/' && currentPath === '/')) {
            link.classList.add('active');
        } else {
            link.classList.remove('active');
        }
    });
}

// Export functions để sử dụng trong HTML
if (typeof window !== 'undefined') {
    window.checkAuth = checkAuth;
    window.getToken = getToken;
    window.getUsername = getUsername;
    window.logout = logout;
    window.fetchWithAuth = fetchWithAuth;
    window.displayUserInfo = displayUserInfo;
    window.verifyToken = verifyToken;
    window.initAuth = initAuth;
    window.highlightCurrentNav = highlightCurrentNav;
}
