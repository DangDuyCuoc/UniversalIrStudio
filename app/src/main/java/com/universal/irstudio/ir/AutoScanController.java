package com.universal.irstudio.ir;

import android.os.Handler;
import android.os.Looper;

import com.universal.irstudio.model.IrProtocol;
import com.universal.irstudio.model.IrTransmitLog;

/**
 * Bộ tự động dò mã (Auto Scan) an toàn theo lô nhỏ:
 * - Bắt buộc độ trễ tối thiểu >= 300 ms để không spam thiết bị.
 * - Có Tạm dừng / Tiếp tục, Dừng hẳn, và ghi nhớ chính xác mã đang phát gần nhất để Lưu mã đang khớp.
 */
public class AutoScanController {

    public interface Listener {
        void onBuocQuet(int buocHienTai, int tongBuoc, int diaChi, int maLenh, IrTransmitLog log);
        void onDoiTrangThai(boolean dangChay, boolean dangTamDung, String trangThaiTv);
        void onHoanTat(String tomTat);
    }

    public static final int DO_TRE_TOI_THIEU_MS = 300;
    public static final int KICH_THUOC_LO_TOI_DA = 256;

    private final IrHardwareManager hardware;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Listener listener;

    private boolean dangChay = false;
    private boolean dangTamDung = false;

    private String tenNut;
    private String hangVaMau;
    private IrProtocol giaoThuc;
    private int tanSoHz;
    private int soLanLap;
    private int diaChiBatDau;
    private int diaChiKetThuc;
    private int lenhBatDau;
    private int lenhKetThuc;
    private int buocNhay;
    private int doTreMs;

    private int diaChiHienTai;
    private int lenhHienTai;
    private int buocHienTai;
    private int tongBuoc;

    private Integer diaChiVuaPhat;
    private Integer lenhVuaPhat;

    private final Runnable scanTask = new Runnable() {
        @Override
        public void run() {
            if (!dangChay || dangTamDung) return;

            if (diaChiHienTai > diaChiKetThuc || buocHienTai >= tongBuoc) {
                dangChay = false;
                dangTamDung = false;
                if (listener != null) {
                    listener.onDoiTrangThai(false, false, "Sẵn sàng (đã hoàn tất lô quét)");
                    listener.onHoanTat("Đã quét xong " + buocHienTai + " mã an toàn.");
                }
                return;
            }

            int dc = diaChiHienTai;
            int ml = lenhHienTai;
            buocHienTai++;
            diaChiVuaPhat = dc;
            lenhVuaPhat = ml;

            IrTransmitLog log = hardware.phatGiaoThuc(
                    tenNut + " [Dò mã]", hangVaMau, giaoThuc, tanSoHz, dc, ml, soLanLap);

            if (listener != null) {
                listener.onBuocQuet(buocHienTai, tongBuoc, dc, ml, log);
            }

            lenhHienTai += buocNhay;
            if (lenhHienTai > lenhKetThuc) {
                lenhHienTai = lenhBatDau;
                diaChiHienTai++;
            }

            if (dangChay && !dangTamDung) {
                handler.postDelayed(this, doTreMs);
            }
        }
    };

    public AutoScanController(IrHardwareManager hardware) {
        this.hardware = hardware;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public boolean isDangChay() {
        return dangChay;
    }

    public boolean isDangTamDung() {
        return dangTamDung;
    }

    public Integer getDiaChiVuaPhat() {
        return diaChiVuaPhat;
    }

    public Integer getLenhVuaPhat() {
        return lenhVuaPhat;
    }

    public void batDau(
            String tenNut, String hangVaMau, IrProtocol giaoThuc, int tanSoHz, int soLanLap,
            int dcStart, int dcEnd, int cmdStart, int cmdEnd, int step, int delayMs
    ) {
        dungHan();
        this.tenNut = tenNut;
        this.hangVaMau = hangVaMau;
        this.giaoThuc = giaoThuc;
        this.tanSoHz = tanSoHz;
        this.soLanLap = Math.max(1, Math.min(soLanLap, 6));
        this.diaChiBatDau = Math.max(0, Math.min(dcStart, giaoThuc.diaChiToiDa));
        this.diaChiKetThuc = Math.max(this.diaChiBatDau, Math.min(dcEnd, giaoThuc.diaChiToiDa));
        this.lenhBatDau = Math.max(0, Math.min(cmdStart, giaoThuc.lenhToiDa));
        this.lenhKetThuc = Math.max(this.lenhBatDau, Math.min(cmdEnd, giaoThuc.lenhToiDa));
        this.buocNhay = Math.max(1, step);
        this.doTreMs = Math.max(DO_TRE_TOI_THIEU_MS, delayMs);

        long soDiaChi = (long) (this.diaChiKetThuc - this.diaChiBatDau) + 1;
        long soLenh = ((long) (this.lenhKetThuc - this.lenhBatDau) / this.buocNhay) + 1;
        // Giới hạn lô an toàn tối đa 256 mã mỗi lượt quét để tránh spam thiết bị
        this.tongBuoc = (int) Math.min(soDiaChi * soLenh, KICH_THUOC_LO_TOI_DA);
        this.buocHienTai = 0;
        this.diaChiHienTai = this.diaChiBatDau;
        this.lenhHienTai = this.lenhBatDau;

        this.dangChay = true;
        this.dangTamDung = false;

        if (listener != null) {
            listener.onDoiTrangThai(true, false,
                    "Đang phát lô " + tongBuoc + " mã (độ trễ " + this.doTreMs + " ms)...");
        }
        handler.post(scanTask);
    }

    public void tamDungHoacTiepTuc() {
        if (!dangChay) return;
        dangTamDung = !dangTamDung;
        if (dangTamDung) {
            handler.removeCallbacks(scanTask);
            if (listener != null) {
                listener.onDoiTrangThai(true, true, "Đã tạm dừng tại bước " + buocHienTai + "/" + tongBuoc);
            }
        } else {
            if (listener != null) {
                listener.onDoiTrangThai(true, false, "Đang tiếp tục dò mã...");
            }
            handler.post(scanTask);
        }
    }

    public void dungHan() {
        handler.removeCallbacks(scanTask);
        boolean truoc = dangChay;
        dangChay = false;
        dangTamDung = false;
        if (truoc && listener != null) {
            listener.onDoiTrangThai(false, false, "Đã dừng hẳn.");
        }
    }
}
