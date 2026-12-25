package com.universal.irstudio.model;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Bản ghi chi tiết 100% tiếng Việt cho mỗi lần phát hồng ngoại.
 */
public class IrTransmitLog {
    public final long thoiGianMs;
    public final String tenNut;
    public final String hangVaMau;
    public final IrProtocol giaoThuc;
    public final int soBit;
    public final int tanSoHz;
    public final Integer diaChi;
    public final Integer maLenh;
    public final int soLanLap;
    public final int[] mangTimingUs;
    public final boolean coMatIr;
    public final boolean hoTroTanSo;
    public final boolean thanhCong;
    public final String thongBao;

    public IrTransmitLog(
            String tenNut,
            String hangVaMau,
            IrProtocol giaoThuc,
            int soBit,
            int tanSoHz,
            Integer diaChi,
            Integer maLenh,
            int soLanLap,
            int[] mangTimingUs,
            boolean coMatIr,
            boolean hoTroTanSo,
            boolean thanhCong,
            String thongBao
    ) {
        this.thoiGianMs = System.currentTimeMillis();
        this.tenNut = tenNut;
        this.hangVaMau = hangVaMau;
        this.giaoThuc = giaoThuc;
        this.soBit = soBit;
        this.tanSoHz = tanSoHz;
        this.diaChi = diaChi;
        this.maLenh = maLenh;
        this.soLanLap = soLanLap;
        this.mangTimingUs = mangTimingUs;
        this.coMatIr = coMatIr;
        this.hoTroTanSo = hoTroTanSo;
        this.thanhCong = thanhCong;
        this.thongBao = thongBao;
    }

    public String dinhDangGio() {
        return new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date(thoiGianMs));
    }

    public String xemTruocTiming(int toiDa) {
        if (mangTimingUs == null || mangTimingUs.length == 0) return "(trống)";
        StringBuilder sb = new StringBuilder();
        int n = Math.min(mangTimingUs.length, toiDa);
        for (int i = 0; i < n; i++) {
            if (i > 0) sb.append(", ");
            sb.append(mangTimingUs[i]);
        }
        if (mangTimingUs.length > toiDa) {
            sb.append(", ... (tổng ").append(mangTimingUs.length).append(" xung)");
        }
        return sb.toString();
    }

    public String chiTietTiengViet() {
        StringBuilder sb = new StringBuilder();
        sb.append("Thời điểm: ").append(dinhDangGio()).append('\n');
        sb.append("Tên nút: ").append(tenNut).append('\n');
        sb.append("Hãng / Mẫu: ").append(hangVaMau).append('\n');
        sb.append("Giao thức: ").append(giaoThuc.tenHienThi)
          .append(soBit > 0 ? " (" + soBit + " bit)" : "").append('\n');
        sb.append("Tần số sóng mang: ").append(tanSoHz).append(" Hz (")
          .append(hoTroTanSo ? "Hỗ trợ" : "Ngoài dải phần cứng").append(")\n");
        sb.append("Mắt hồng ngoại: ").append(coMatIr ? "Có" : "Không có mắt hồng ngoại").append('\n');
        sb.append("Địa chỉ: ").append(diaChi == null ? "Không áp dụng"
                : String.format(Locale.US, "%d (0x%02X)", diaChi, diaChi)).append('\n');
        sb.append("Mã lệnh: ").append(maLenh == null ? "Không áp dụng"
                : String.format(Locale.US, "%d (0x%02X)", maLenh, maLenh)).append('\n');
        sb.append("Số lần lặp: ").append(soLanLap).append('\n');
        sb.append("Trạng thái phát: ").append(thanhCong ? "THÀNH CÔNG" : "THẤT BẠI")
          .append(" — ").append(thongBao).append('\n');
        sb.append("Mảng timing (µs): [").append(xemTruocTiming(64)).append("]");
        return sb.toString();
    }

    public String dongNhatKy() {
        return String.format(Locale.US,
                "[%s] %s (%s) | %s @%dHz | ĐC=%s Lệnh=%s | Lặp=%d | %s: %s",
                dinhDangGio(),
                tenNut,
                hangVaMau,
                giaoThuc.name(),
                tanSoHz,
                diaChi == null ? "-" : String.format(Locale.US, "%d(0x%X)", diaChi, diaChi),
                maLenh == null ? "-" : String.format(Locale.US, "%d(0x%X)", maLenh, maLenh),
                soLanLap,
                thanhCong ? "OK" : "LỖI",
                thongBao);
    }
}
