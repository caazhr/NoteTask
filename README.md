# NoteTask
Program ini dibuat untuk memenuhi Tugas 11 mata kuliah Komputasi Awan dan Terdistribusi, yaitu membangun aplikasi web NoteTask untuk membantu mahasiswa mengelola tugas. Aplikasi ini menggunakan Java, HTML, CSS, JavaScript, dan MySQL.

NoteTask adalah aplikasi web manajemen tugas yang dirancang khusus untuk membantu mahasiswa mencatat, mengelompokkan, memantau progres, dan mengatur tenggat waktu (*deadline*) tugas kuliah, organisasi, proyek, maupun kegiatan pribadi secara terorganisir.

## Teknologi yang Digunakan

- **Frontend:** HTML5, CSS3, JavaScript (Vanilla JS, Fetch API)
- **Backend:** Java (`com.sun.net.httpserver.HttpServer`, HTTP REST API)
- **Format Pertukaran Data:** JSON
- **Database:** MySQL
- **Koneksi Database:** JDBC menggunakan **MySQL Connector/J** (`backend/lib/mysql-connector-j.jar`)
- **Keamanan:** Password hashing dengan `PBKDF2WithHmacSHA256` + salt acak, `PreparedStatement` untuk mencegah SQL Injection, manajemen session token (`HttpOnly` cookie & Bearer token), serta pemeriksaan kepemilikan data di setiap operasi CRUD.

## Fitur Aplikasi

1. **Register (Daftar Akun)**
   - Pendaftaran akun baru dengan Nama Lengkap, Username, Email, Password, dan Konfirmasi Password.
   - Validasi input di frontend & backend, pengecekan keunikan username/email, serta penyimpanan password dalam bentuk hash.
2. **Login & Session**
   - Masuk menggunakan username atau email dan password yang diverifikasi terhadap database MySQL.
3. **Dashboard**
   - Ringkasan jumlah total tugas, tugas belum selesai, tugas sedang dikerjakan, dan tugas sudah selesai dalam bentuk card.
   - Daftar tugas terbaru dan daftar tugas dengan deadline terdekat.
4. **Manajemen Kategori**
   - Tambah, lihat, edit, dan hapus kategori tugas (contoh: *Kuliah*, *Organisasi*, *Pribadi*, *Proyek*).
   - Setiap kategori terikat dengan akun pengguna yang membuatnya.
5. **Manajemen Tugas**
   - Tambah, lihat (format tabel), edit, hapus, dan ubah status tugas secara langsung (`Belum Dikerjakan`, `Sedang Dikerjakan`, `Selesai`).
   - Pilih kategori tugas, tentukan deadline, cari tugas berdasarkan judul, serta filter berdasarkan kategori dan status.
6. **Kalender Tugas**
   - Tampilan kalender bulanan interaktif untuk memantau deadline tugas per tanggal, mencari tugas di kalender, menandai tugas selesai, serta menambahkan tugas langsung pada tanggal terpilih.
7. **Pengaturan Akun**
   - Lihat profil, perbarui nama lengkap, username, email, serta ubah password yang tersimpan langsung ke MySQL.
8. **Keluar Akun (Logout)**
   - Mengakhiri session aktif di backend dan mengarahkan pengguna kembali ke halaman Login.
