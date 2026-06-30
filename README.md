# 🛒 MiniMarket POS (Point of Sale) System

Aplikasi kasir desktop interaktif yang dibangun menggunakan **Java GUI (Swing)** dan **MySQL**. Aplikasi ini dirancang untuk mendigitalisasi proses transaksi kasir dan manajemen stok barang secara efisien pada skala minimarket atau toko Alat Tulis Kantor (ATK).

## ✨ Fitur Utama

### 🛍️ Tab Transaksi (Kasir)
- **Sistem Keranjang Belanja:** Memasukkan barang ke keranjang dengan kalkulasi subtotal dan *grand total* otomatis.
- **Validasi Stok Cerdas:** Mencegah kasir menginput jumlah barang yang melebihi ketersediaan stok fisik di database.
- **Pencarian Barang:** Fitur cari barang berdasarkan ID atau Nama (bisa diintegrasikan dengan *Barcode Scanner*).
- **Cetak Struk Digital:** Menghasilkan struk transaksi berformat HTML yang otomatis memicu dialog *Print* pada *browser* bawaan (mendukung format *Thermal Printer*).

### 📦 Tab Stok Barang (Manajemen Inventory)
- **CRUD (Create, Read, Update, Delete):** Mengelola data barang dengan logika *Upsert* (Update jika ID sudah ada, Insert jika ID baru).
- **Live-Search:** Mencari barang secara *real-time* di tabel menggunakan *Regex filter*.
- **Cek Ketersediaan ID:** Memeriksa apakah ID barang tersedia atau sudah terdaftar sebelum melakukan penyimpanan.
- **Ekspor Laporan:** Mengekspor data tabel stok ke dalam format file **CSV** (UTF-8 + BOM) yang rapi saat dibuka di Microsoft Excel.

## 💻 Teknologi yang Digunakan
- **Bahasa Pemrograman:** Java (JDK 8+)
- **GUI Framework:** Java Swing (menggunakan tema modern *Nimbus Look and Feel*)
- **Database:** MySQL
- **Library Tambahan:** `mysql-connector-j-8.x.x.jar` (JDBC)

## 🚀 Persiapan & Cara Instalasi

1. **Clone Repository:**
   ```bash
   git clone [https://github.com/username-kamu/nama-repo-kamu.git](https://github.com/username-kamu/nama-repo-kamu.git)
