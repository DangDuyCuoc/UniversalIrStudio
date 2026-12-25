# AGENTS.md — Hướng dẫn cho AI Coding Agent (`UniversalIrStudio`)

Tài liệu này cung cấp đầy đủ bối cảnh kiến trúc, quy tắc kỹ thuật bất di bất dịch, luồng dữ liệu và cách build để bất kỳ AI lập trình nào (Antigravity, Claude Code, Codex, Cursor...) đọc vào có thể tiếp tục phát triển **Universal IR Studio** chính xác mà không làm hỏng thiết kế hiện có.

---

## 1. Tổng quan dự án
- **Tên ứng dụng:** Universal IR Studio (`com.universal.irstudio`)
- **Mục tiêu:** Bộ phát & dò mã hồng ngoại đa năng chạy **100% offline** trên Android qua `ConsumerIrManager`, giao diện **100% tiếng Việt có dấu**.
- **Stack kỹ thuật:** Thuần **Java 11 + Android Framework** (`Activity`, `ConsumerIrManager`, `GZIPInputStream`, `org.json`, `Vibrator`), **không phụ thuộc thư viện ngoài (zero external dependencies)** → APK luôn siêu nhẹ (~130 KB) và build được cả bằng Gradle (PC/Android Studio) lẫn trực tiếp trên điện thoại (`aapt2 + javac + d8 + apksigner`).

---

## 2. Quy tắc bắt buộc (KHÔNG ĐƯỢC VI PHẠM)
1. **100% Tiếng Việt có dấu trên UI & thông báo:** Không để sót chuỗi tiếng Anh hay tiếng Việt không dấu ở nhãn nút, trạng thái, hộp thoại, thông báo lỗi.
2. **Chống bịa mã (Strict Verification Rule):**
   - Mọi mã nạp từ kho IRDB / Flipper-IRDB / OEM Preset chưa được người dùng thử thành công trên thiết bị thật **BẮT BUỘC** có `daXacMinh = false` và `trangThai = "ĐỀ XUẤT"` (hoặc `"CHƯA XÁC MINH"` nếu khung rỗng).
   - **Chỉ** chuyển sang `daXacMinh = true`, `trangThai = "ĐÃ XÁC MINH"` sau khi người dùng xác nhận phản hồi thực tế.
3. **Đơn vị thời gian tuyệt đối là micro giây (`µs`):**
   - Mọi mảng xung truyền vào `ConsumerIrManager.transmit(carrierHz, int[] patternUs)` phải xen kẽ `Mark, Space, Mark, Space...` tính bằng `µs`. Tuyệt đối không nhầm `ms` với `µs`.
4. **Kho mã offline gọn nhẹ (Lazy-Load GZIP):**
   - Không nhồi JSON thô hay bảng mã khổng lồ vào mã nguồn Java.
   - Dữ liệu thiết bị nằm trong `app/src/main/assets/ir_packs/*.json.gz` (nén GZIP level 9) kèm `index.json` nhẹ. Ứng dụng chỉ giải nén đúng gói hãng khi người dùng chọn/tìm kiếm.
5. **An toàn khi quét dải (Auto Scan):**
   - Luôn có độ trễ tối thiểu `>= 300 ms`, giới hạn lô tối đa `256` mã/lượt, có đủ nút **Tạm dừng**, **Dừng hẳn**, và **Lưu mã đang khớp**.

---

## 3. Cấu trúc mã nguồn

```text
UniversalIrStudio/
├── AGENTS.md                        # Tài liệu kỹ thuật dành cho AI Agents (file này)
├── README.md                        # Hướng dẫn sử dụng & build cho người dùng
├── settings.gradle / build.gradle   # Cấu hình Gradle chuẩn Android Studio
├── scripts/
│   ├── build_packs.py               # Tải kho IRDB thật + sinh *.json.gz, index.json, preset_bank.json.gz
│   └── build_apk.sh                 # Build & ký UniversalIrStudio.apk trực tiếp trên Android
└── app/src/main/
    ├── AndroidManifest.xml          # Quyền TRANSMIT_IR, VIBRATE, icon @mipmap/ic_launcher
    ├── assets/ir_packs/
    │   ├── index.json               # Chỉ mục siêu nhẹ danh sách hãng/loại thiết bị
    │   ├── preset_bank.json.gz      # Bộ mẫu dò nhanh đa loại thiết bị (TV, Amply/AV, Quạt)
    │   └── <hang>.json.gz           # Gói mã từng hãng nén GZIP (tải lười)
    └── java/com/universal/irstudio/
        ├── model/
        │   ├── IrProtocol.java      # Enum 10 giao thức + RAW + PRONTO
        │   ├── IrCommandEntry.java  # 1 nút lệnh (hỗ trợ cả schema tiếng Việt & nhập JSON ngoài)
        │   ├── DeviceProfile.java   # Hồ sơ thiết bị (nhiều nút, nhóm nút)
        │   ├── PackIndexEntry.java  # Mục chỉ mục trong index.json
        │   ├── PresetProfile.java   # 1 bộ mẫu trong Preset Bank + hàm apVaoThietBi()
        │   └── IrTransmitLog.java   # Chi tiết lần phát IR tiếng Việt
        ├── ir/
        │   ├── UniversalIrEncoder.java  # Mã hóa µs: SIRC 12/15/20, NEC/NEC_EXT, Samsung32, LG28, Panasonic48, RC5, RC6, FAN_12BIT
        │   ├── RawProntoParser.java     # Parse Raw Timing (µs) & Pronto HEX (0000) + cảnh báo ms/µs
        │   ├── IrHardwareManager.java   # Wrapper ConsumerIrManager (hasIrEmitter, carrierFrequencies)
        │   └── AutoScanController.java  # Quét dải an toàn theo lô nhỏ (Pause/Resume/Stop)
        ├── data/
        │   └── IrPackRepository.java    # Lazy-load .json.gz, preset_bank.json.gz, Yêu thích, lưu override, nhập/xuất JSON
        └── ui/
            ├── UiKit.java               # Helper UI dark theme không phụ thuộc AndroidX
            └── MainActivity.java        # 4 tab: THIẾT BỊ | ĐIỀU KHIỂN | DÒ MÃ | DEBUG
```

---

## 4. Hướng dẫn mở rộng cho AI Agent
- **Thêm giao thức IR mới** (ví dụ: Daikin AC, Mitsubishi AC, Midea AC, Sharp, JVC, PT2262...):
  1. Khai báo hằng số trong `model/IrProtocol.java` (tên tiếng Việt, số bit, tần số mặc định, max address/command).
  2. Triển khai bộ tạo mảng xung `µs` trong `ir/UniversalIrEncoder.java`.
  3. Chạy unit test xác nhận độ dài mảng chẵn và không có xung `< 200 µs`.
- **Mở rộng kho mã offline hoặc Preset Bank:**
  1. Bổ sung nguồn CSV (`probonopd/irdb`, `Lucaslhm/Flipper-IRDB`) hoặc bộ mẫu vào `scripts/build_packs.py`.
  2. Chạy `python3 scripts/build_packs.py` để tái tạo `assets/ir_packs/*.json.gz`, `index.json` và `preset_bank.json.gz`.
- **Luồng UI Tab `DÒ MÃ`:**
  - Mặc định hiển thị **Thử bộ mẫu nhanh đa thiết bị (Preset Bank)** lọc theo danh mục (`Tất cả`, `Quạt`, `TV`, `Amply / AV`, `Điều hòa`, `Đầu phát`).
  - Nút giữ lâu trên tab **ĐIỀU KHIỂN** mở hộp thoại **Gán lại nút này** (`−1 Lệnh`, `Phát thử`, `+1 Lệnh`, `Lưu (Đã xác minh)`, `Quét nâng cao / Raw`).
  - Phần **Quét nâng cao & Raw / Pronto** thu gọn mặc định phía dưới.

---

## 5. Lệnh Build & Kiểm thử
- **Build trên Android (Antigravity / Termux):**
  ```bash
  bash scripts/build_apk.sh
  ```
  Đầu ra: `UniversalIrStudio.apk` (đã ký & `apksigner verify`).
- **Build trên PC / Android Studio:**
  ```bash
  python3 scripts/build_packs.py
  ./gradlew assembleDebug
  ```
- **Lưu ý Android:** Khi cập nhật bản mới có thay đổi icon/manifest, nhớ tăng `android:versionCode` trong `app/src/main/AndroidManifest.xml` để Launcher (HyperOS/MIUI) cập nhật cache.
