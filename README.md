# Universal IR Studio (Bộ phát hồng ngoại đa năng offline)

Ứng dụng Android phát và dò mã hồng ngoại đa năng chạy **100% offline** qua `ConsumerIrManager`, giao diện **100% tiếng Việt có dấu**, APK siêu nhẹ (~130 KB).

> **Dành cho AI Coding Agent / Lập trình viên tiếp nhận dự án:** Hãy đọc file [`AGENTS.md`](./AGENTS.md) để nắm toàn bộ kiến trúc, quy ước chống bịa mã, danh sách giao thức và quy trình build.

## 1. Tính năng nổi bật
- **Kho mã offline nén GZIP tải lười (`assets/ir_packs/*.json.gz`):**
  - Chỉ đọc `index.json` khi mở app; chỉ giải nén từng gói hãng khi người dùng chọn/tìm kiếm (tiết kiệm ~90% dung lượng).
  - Tích hợp sẵn **13 hãng | 19 thiết bị | 524 nút lệnh** (TV, Amply/AV, Quạt, Điều hòa) từ `probonopd/irdb` + hỗ trợ **Nhập hồ sơ JSON có sẵn** và lưu **Yêu thích**.
- **Thử bộ mẫu nhanh đa thiết bị (Preset Bank) kiểu Điều khiển Mi:**
  - Lọc theo loại thiết bị (`TV`, `Amply / AV`, `Quạt`, `Tất cả`).
  - Bấm **Phát thử** → **Không phản hồi → Mẫu tiếp** → **Có phản hồi → Áp toàn bộ nút**.
  - Bấm giữ bất kỳ nút nào trên bảng điều khiển để mở hộp thoại **Gán lại nút này** (`−1 / +1 Lệnh` trên đúng địa chỉ đã khớp).
- **10 giao thức IR + Raw Timing (µs) + Pronto HEX:**
  - Sony SIRC (12/15/20-bit), NEC (chuẩn & mở rộng 16-bit), Samsung32, LG28, Panasonic (Kaseikyo 48-bit), Philips RC5 & RC6, **Quạt 12-bit (`FAN_12BIT` — Symphony/OEM)**, Raw Timing (µs), Pronto HEX (0000).
- **Chẩn đoán phần cứng & Xuất dữ liệu:**
  - Kiểm tra `ConsumerIrManager.hasIrEmitter()` và `carrierFrequencies`.
  - Hiển thị đầy đủ chi tiết lần phát gần nhất (mảng timing `µs`, tần số, địa chỉ, mã lệnh) và **Xuất hồ sơ JSON / Xuất nhật ký**.

## 2. Hướng dẫn Build & Cài APK

### Build trực tiếp trên Android (Antigravity / Termux)
```bash
bash scripts/build_apk.sh
```
File đầu ra: `UniversalIrStudio.apk`.

### Build trên PC / Android Studio
```bash
python3 scripts/build_packs.py
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
