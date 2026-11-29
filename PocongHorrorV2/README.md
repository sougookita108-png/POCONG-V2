# Pocong Horror v2 (Fabric, Minecraft Java 1.21.1)

Hantu pocong yang **hanya meneror di malam hari** (Overworld). Tidak spawn seperti mob biasa — diatur "sutradara teror"
yang memilih kejadian untuk tiap pemain secara acak.

## Kejadian teror (malam)

| Kejadian | Apa yang terjadi |
|---|---|
| **Chat palsu** | Tiba-tiba muncul chat `<namamu> aku di belakang mu` padahal tidak ada siapa-siapa, lalu terdengar langkah kaki mendekat dari belakang. 60% disusul kejadian "di depan mata". |
| **Di depan mata** | Saat kamu sedang jalan, pocong muncul mendadak tepat di depanmu -> jumpscare layar penuh. |
| **Ngintip dari kejauhan** | Pocong berdiri diam jauh (16-26 blok), badan miring seperti mengintip dari balik pohon/dinding. Kalau kamu membuang muka, ia **teleport** pelan-pelan mendekat. Kalau kamu **terus menatapnya (~2 detik)** ia **mengejar dengan melompat** (bukan teleport). Kena = jumpscare + 4 damage. |
| **Ngintip saat tidur** | Saat kamu tidur, pocong muncul di dekat ranjang, teleport makin dekat (detak jantung terdengar), lalu jumpscare dan kamu terbangun paksa. |

Pocong yang diserang saat ngintip/menyergap akan melenyap. Saat mengejar, ia bisa dipukul (HP 30).

## Jumpscare
- 3 gambar wajah berbeda (kain kafan menempel di wajah, mulut menganga, mata melotot + senyum robek) berkedip cepat.
- Guncangan, glitch potongan layar, pemisahan warna merah/cyan, static, scanline, kilat putih/merah.
- Suara berlapis (semua suara vanilla), efek Blindness + Darkness + Slowness.
- Setelah jumpscare, wajah muncul sekilas 3 kali + detak jantung.

## Perintah uji (butuh OP)
```
/pocong chat    chat palsu + langkah kaki
/pocong front   pocong di depan mata + jumpscare
/pocong peek    pocong ngintip dari jauh (tatap terus = dikejar)
/pocong chase   langsung dikejar (lompat)
/pocong sleep   ngintip saat tidur (harus sedang tidur di ranjang, malam hari)
/pocong clear   hapus pocong aktif
```
Perintah ini mengabaikan waktu siang/malam dan mode Creative. Kejadian otomatis hanya jalan malam hari
untuk pemain Survival/Adventure.

## Cara build
Syarat: **JDK 21** dan **Gradle 8.10+** (atau IntelliJ IDEA).
```
cd PocongHorror
gradle wrapper --gradle-version 8.10
./gradlew build            # Windows: gradlew.bat build
```
Hasil: `build/libs/pocong-horror-1.0.0.jar`. Taruh di folder `mods` bersama **Fabric API**.

## Kustomisasi
- `PocongConfig.java`: jeda kejadian, peluang, kalimat chat, jarak ngintip, lama menatap, kecepatan lompat, damage.
- Gambar jumpscare: `textures/gui/jumpscare_1.png`, `_2.png`, `_3.png` (1024x1024) — boleh diganti gambarmu.
- Pocong spawn egg masih ada untuk uji coba (ia akan mengintip pemain terdekat).
