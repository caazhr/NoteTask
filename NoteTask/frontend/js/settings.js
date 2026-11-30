/**
 * NoteTask - Logika Halaman Pengaturan Akun
 */

document.addEventListener("DOMContentLoaded", async () => {
    NoteTask.initAppShell();
    const user = await NoteTask.requireAuth();
    if (!user) return;

    await loadProfile();

    document.getElementById("profileForm").addEventListener("submit", handleUpdateProfile);
    document.getElementById("passwordForm").addEventListener("submit", handleChangePassword);
});

async function loadProfile() {
    try {
        const res = await NoteTask.request("/api/user/profile");
        const profile = res.data;
        hydrateProfileView(profile);
    } catch (err) {
        NoteTask.showToast(err.message || "Gagal memuat data profil.", "error");
    }
}

function hydrateProfileView(profile) {
    document.getElementById("profileAvatarLg").textContent = NoteTask.getInitials(profile.full_name || profile.username);
    document.getElementById("profileBannerName").textContent = profile.full_name || "-";
    document.getElementById("profileBannerMeta").textContent =
        `@${profile.username} • ${profile.email} • Bergabung ${NoteTask.formatDate(profile.created_at)}`;

    document.getElementById("fullNameInput").value = profile.full_name || "";
    document.getElementById("usernameInput").value = profile.username || "";
    document.getElementById("emailInput").value = profile.email || "";

    NoteTask.setSession(NoteTask.getToken(), profile);
    NoteTask.updateNavbarUser(profile);
}

async function handleUpdateProfile(e) {
    e.preventDefault();
    const full_name = document.getElementById("fullNameInput").value.trim();
    const username = document.getElementById("usernameInput").value.trim();
    const email = document.getElementById("emailInput").value.trim();
    const btn = document.getElementById("saveProfileBtn");

    if (!full_name || !username || !email) {
        NoteTask.showToast("Nama lengkap, username, dan email wajib diisi.", "error");
        return;
    }
    if (!/^[A-Za-z0-9._-]{3,50}$/.test(username)) {
        NoteTask.showToast("Username harus 3-50 karakter (huruf, angka, titik, garis bawah, atau tanda hubung).", "error");
        return;
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
        NoteTask.showToast("Format email tidak valid.", "error");
        return;
    }

    btn.disabled = true;
    btn.textContent = "Menyimpan...";
    try {
        await NoteTask.request("/api/user/profile", {
            method: "PUT",
            body: { full_name, username, email },
        });
        NoteTask.showToast("Informasi profil berhasil diperbarui.");
        await loadProfile();
    } catch (err) {
        NoteTask.showToast(err.message, "error");
    } finally {
        btn.disabled = false;
        btn.textContent = "Simpan Perubahan";
    }
}

async function handleChangePassword(e) {
    e.preventDefault();
    const current_password = document.getElementById("currentPasswordInput").value;
    const new_password = document.getElementById("newPasswordInput").value;
    const confirm_password = document.getElementById("confirmPasswordInput").value;
    const btn = document.getElementById("savePasswordBtn");

    if (!current_password || !new_password || !confirm_password) {
        NoteTask.showToast("Semua kolom kata sandi wajib diisi.", "error");
        return;
    }
    if (new_password.length < 6) {
        NoteTask.showToast("Password baru minimal 6 karakter.", "error");
        return;
    }
    if (new_password !== confirm_password) {
        NoteTask.showToast("Konfirmasi password baru tidak cocok.", "error");
        return;
    }

    btn.disabled = true;
    btn.textContent = "Memperbarui...";
    try {
        await NoteTask.request("/api/user/password", {
            method: "PUT",
            body: { current_password, new_password, confirm_password },
        });
        NoteTask.showToast("Password berhasil diperbarui.");
        document.getElementById("passwordForm").reset();
    } catch (err) {
        NoteTask.showToast(err.message, "error");
    } finally {
        btn.disabled = false;
        btn.textContent = "Ubah Password";
    }
}
