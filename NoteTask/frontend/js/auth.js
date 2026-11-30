/**
 * NoteTask - Modul Autentikasi & Utilitas API bersama
 */

(function () {
    const TOKEN_KEY = "notetask_token";
    const USER_KEY = "notetask_user";

    function getApiBase() {
        const origin = window.location.origin;
        if (origin && origin !== "null" && (origin.endsWith(":8080") || origin.startsWith("http"))) {
            if (window.location.port && window.location.port !== "8080") {
                return "http://localhost:8080";
            }
            return "";
        }
        return "http://localhost:8080";
    }

    const API_BASE = getApiBase();

    function getToken() {
        return localStorage.getItem(TOKEN_KEY);
    }

    function setSession(token, user) {
        if (token) localStorage.setItem(TOKEN_KEY, token);
        if (user) localStorage.setItem(USER_KEY, JSON.stringify(user));
    }

    function clearSession() {
        localStorage.removeItem(TOKEN_KEY);
        localStorage.removeItem(USER_KEY);
    }

    function getCachedUser() {
        try {
            const raw = localStorage.getItem(USER_KEY);
            return raw ? JSON.parse(raw) : null;
        } catch {
            return null;
        }
    }

    async function request(endpoint, options = {}) {
        const headers = Object.assign(
            { "Content-Type": "application/json" },
            options.headers || {}
        );
        const token = getToken();
        if (token) {
            headers["Authorization"] = "Bearer " + token;
        }

        const response = await fetch(API_BASE + endpoint, {
            method: options.method || "GET",
            headers,
            credentials: "include",
            body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
        });

        let payload = {};
        try {
            payload = await response.json();
        } catch {
            payload = { success: false, message: "Respons server tidak valid." };
        }

        if (response.status === 401 && !options.skipAuthRedirect) {
            clearSession();
            if (!isAuthPage()) {
                window.location.href = "login.html";
            }
            throw new Error(payload.message || "Sesi berakhir. Silakan login kembali.");
        }

        if (!response.ok || payload.success === false) {
            throw new Error(payload.message || "Terjadi kesalahan pada permintaan.");
        }

        return payload;
    }

    function isAuthPage() {
        const path = window.location.pathname.toLowerCase();
        return path.endsWith("login.html") || path.endsWith("register.html");
    }

    function escapeHtml(str) {
        if (str === null || str === undefined) return "";
        return String(str)
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;")
            .replace(/'/g, "&#39;");
    }

    function formatDate(dateStr) {
        if (!dateStr) return "-";
        const clean = String(dateStr).slice(0, 10);
        const parts = clean.split("-");
        if (parts.length !== 3) return dateStr;
        const months = [
            "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
            "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
        ];
        const y = parseInt(parts[0], 10);
        const m = parseInt(parts[1], 10) - 1;
        const d = parseInt(parts[2], 10);
        if (isNaN(y) || isNaN(m) || isNaN(d) || m < 0 || m > 11) return dateStr;
        return `${d} ${months[m]} ${y}`;
    }

    function isOverdue(dateStr, status) {
        if (!dateStr || status === "Selesai") return false;
        const today = new Date();
        today.setHours(0, 0, 0, 0);
        const target = new Date(dateStr.slice(0, 10) + "T00:00:00");
        return target < today;
    }

    function getInitials(name) {
        if (!name) return "U";
        const words = name.trim().split(/\s+/);
        if (words.length === 1) return words[0].slice(0, 2).toUpperCase();
        return (words[0][0] + words[1][0]).toUpperCase();
    }

    function getFirstName(fullName, fallback = "Mahasiswa") {
        if (!fullName || !fullName.trim()) return fallback;
        return fullName.trim().split(/\s+/)[0];
    }

    function statusBadgeClass(status) {
        if (status === "Selesai") return "badge-status-selesai";
        if (status === "Sedang Dikerjakan") return "badge-status-sedang";
        return "badge-status-belum";
    }

    function showToast(message, type = "success") {
        let container = document.querySelector(".toast-container");
        if (!container) {
            container = document.createElement("div");
            container.className = "toast-container";
            document.body.appendChild(container);
        }
        const toast = document.createElement("div");
        toast.className = `toast toast-${type}`;
        toast.textContent = message;
        container.appendChild(toast);

        setTimeout(() => {
            toast.style.opacity = "0";
            toast.style.transform = "translateY(-6px)";
            toast.style.transition = "all 0.2s ease";
            setTimeout(() => toast.remove(), 220);
        }, 3200);
    }

    function updateNavbarUser(user) {
        if (!user) return;
        const nameEl = document.getElementById("navUserName");
        const dropdownNameEl = document.getElementById("dropdownUserName");
        const handleEl = document.getElementById("navUserHandle");
        const avatarEl = document.getElementById("navUserAvatar");

        if (nameEl) nameEl.textContent = getFirstName(user.full_name, user.username || "Mahasiswa");
        if (dropdownNameEl) dropdownNameEl.textContent = user.full_name || "Mahasiswa";
        if (handleEl) handleEl.textContent = "@" + (user.username || "");
        if (avatarEl) avatarEl.textContent = getInitials(user.full_name || user.username);
    }

    async function requireAuth() {
        const cached = getCachedUser();
        if (cached) {
            updateNavbarUser(cached);
        }
        try {
            const res = await request("/api/auth/me");
            if (res.data) {
                setSession(getToken(), res.data);
                updateNavbarUser(res.data);
                return res.data;
            }
        } catch {
            clearSession();
            window.location.href = "login.html";
            return null;
        }
        return null;
    }

    async function performLogout() {
        try {
            await request("/api/auth/logout", { method: "POST", skipAuthRedirect: true });
        } catch {
            // Tetap hapus sesi lokal meskipun jaringan error
        } finally {
            clearSession();
            window.location.href = "login.html";
        }
    }

    function initAppShell() {
        // Mobile sidebar drawer toggle
        const menuToggle = document.getElementById("menuToggle");
        const sidebar = document.getElementById("sidebar");
        const overlay = document.getElementById("sidebarOverlay");

        function closeSidebar() {
            if (sidebar) sidebar.classList.remove("open");
            if (overlay) overlay.classList.remove("active");
        }

        if (menuToggle && sidebar && overlay) {
            menuToggle.addEventListener("click", () => {
                sidebar.classList.toggle("open");
                overlay.classList.toggle("active");
            });
            overlay.addEventListener("click", closeSidebar);
        }

        // Top-right user profile dropdown
        const userMenuBtn = document.getElementById("userMenuBtn");
        const userDropdown = document.getElementById("userDropdown");
        if (userMenuBtn && userDropdown) {
            userMenuBtn.addEventListener("click", (e) => {
                e.stopPropagation();
                const isOpen = userDropdown.classList.toggle("open");
                userMenuBtn.setAttribute("aria-expanded", String(isOpen));
            });
            document.addEventListener("click", (e) => {
                if (!userDropdown.contains(e.target) && !userMenuBtn.contains(e.target)) {
                    userDropdown.classList.remove("open");
                    userMenuBtn.setAttribute("aria-expanded", "false");
                }
            });
        }

        // Logout buttons (sidebar + dropdown)
        const logoutBtn = document.getElementById("logoutBtn");
        if (logoutBtn) logoutBtn.addEventListener("click", performLogout);

        const dropdownLogoutBtn = document.getElementById("dropdownLogoutBtn");
        if (dropdownLogoutBtn) dropdownLogoutBtn.addEventListener("click", performLogout);
    }

    window.NoteTask = {
        request,
        getToken,
        setSession,
        clearSession,
        getCachedUser,
        requireAuth,
        initAppShell,
        updateNavbarUser,
        escapeHtml,
        formatDate,
        isOverdue,
        getInitials,
        getFirstName,
        statusBadgeClass,
        showToast,
    };

    // =====================================================
    // Handler Khusus Halaman Login & Register
    // =====================================================
    function showFormAlert(el, message, type = "error") {
        if (!el) return;
        el.textContent = message;
        el.className = `alert alert-${type} show`;
    }

    function hideFormAlert(el) {
        if (!el) return;
        el.className = "alert";
        el.textContent = "";
    }

    function bindPasswordToggles() {
        const eyeOpenSvg = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle></svg>`;
        const eyeClosedSvg = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line></svg>`;

        document.querySelectorAll("[data-toggle-password]").forEach((btn) => {
            btn.addEventListener("click", () => {
                const targetId = btn.getAttribute("data-toggle-password");
                const input = document.getElementById(targetId);
                if (!input) return;
                const isHidden = input.type === "password";
                input.type = isHidden ? "text" : "password";
                btn.innerHTML = isHidden ? eyeClosedSvg : eyeOpenSvg;
            });
        });
    }

    document.addEventListener("DOMContentLoaded", () => {
        bindPasswordToggles();

        const loginForm = document.getElementById("loginForm");
        const registerForm = document.getElementById("registerForm");

        if ((loginForm || registerForm) && getToken()) {
            request("/api/auth/me", { skipAuthRedirect: true })
                .then(() => {
                    window.location.href = "dashboard.html";
                })
                .catch(() => {
                    clearSession();
                });
        }

        if (loginForm) {
            const alertBox = document.getElementById("authAlert");
            const params = new URLSearchParams(window.location.search);
            if (params.get("registered") === "1") {
                showFormAlert(alertBox, "Pendaftaran berhasil! Silakan masuk menggunakan akun Anda.", "success");
            }

            loginForm.addEventListener("submit", async (e) => {
                e.preventDefault();
                hideFormAlert(alertBox);

                const identifier = document.getElementById("identifier").value.trim();
                const password = document.getElementById("password").value;
                const submitBtn = loginForm.querySelector('button[type="submit"]');

                if (!identifier || !password) {
                    showFormAlert(alertBox, "Email/username dan password wajib diisi.");
                    return;
                }

                submitBtn.disabled = true;
                submitBtn.textContent = "Memproses...";

                try {
                    const res = await request("/api/auth/login", {
                        method: "POST",
                        skipAuthRedirect: true,
                        body: { identifier, password },
                    });
                    setSession(res.data.token, res.data.user);
                    window.location.href = "dashboard.html";
                } catch (err) {
                    showFormAlert(alertBox, err.message);
                } finally {
                    submitBtn.disabled = false;
                    submitBtn.textContent = "Login";
                }
            });
        }

        if (registerForm) {
            const alertBox = document.getElementById("authAlert");

            registerForm.addEventListener("submit", async (e) => {
                e.preventDefault();
                hideFormAlert(alertBox);

                const full_name = document.getElementById("full_name").value.trim();
                const username = document.getElementById("username").value.trim();
                const email = document.getElementById("email").value.trim();
                const password = document.getElementById("password").value;
                const confirm_password = document.getElementById("confirm_password").value;
                const submitBtn = registerForm.querySelector('button[type="submit"]');

                if (!full_name || !username || !email || !password || !confirm_password) {
                    showFormAlert(alertBox, "Seluruh kolom pendaftaran wajib diisi.");
                    return;
                }
                if (full_name.length < 2) {
                    showFormAlert(alertBox, "Nama lengkap minimal 2 karakter.");
                    return;
                }
                if (!/^[A-Za-z0-9._-]{3,50}$/.test(username)) {
                    showFormAlert(alertBox, "Username harus 3-50 karakter (huruf, angka, titik, garis bawah, atau tanda hubung).");
                    return;
                }
                if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
                    showFormAlert(alertBox, "Format email tidak valid.");
                    return;
                }
                if (password.length < 6) {
                    showFormAlert(alertBox, "Password minimal 6 karakter.");
                    return;
                }
                if (password !== confirm_password) {
                    showFormAlert(alertBox, "Konfirmasi password tidak cocok.");
                    return;
                }

                submitBtn.disabled = true;
                submitBtn.textContent = "Mendaftar...";

                try {
                    await request("/api/auth/register", {
                        method: "POST",
                        skipAuthRedirect: true,
                        body: { full_name, username, email, password, confirm_password },
                    });
                    window.location.href = "login.html?registered=1";
                } catch (err) {
                    showFormAlert(alertBox, err.message);
                } finally {
                    submitBtn.disabled = false;
                    submitBtn.textContent = "Daftar";
                }
            });
        }
    });
})();
