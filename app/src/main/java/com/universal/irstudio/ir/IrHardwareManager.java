package com.universal.irstudio.ir;

import android.content.Context;
import android.hardware.ConsumerIrManager;

import com.universal.irstudio.model.IrCommandEntry;
import com.universal.irstudio.model.IrProtocol;
import com.universal.irstudio.model.IrTransmitLog;

import java.util.Locale;

/**
 * Lớp giao tiếp phần cứng ConsumerIrManager với thông báo 100% tiếng Việt có dấu.
 */
public class IrHardwareManager {
    private final ConsumerIrManager irManager;
    private final boolean coMatIr;
    private final ConsumerIrManager.CarrierFrequencyRange[] daiTanSo;

    public IrHardwareManager(Context context) {
        ConsumerIrManager mgr = null;
        boolean has = false;
        ConsumerIrManager.CarrierFrequencyRange[] ranges = null;
        try {
            mgr = (ConsumerIrManager) context.getSystemService(Context.CONSUMER_IR_SERVICE);
            if (mgr != null) {
                has = mgr.hasIrEmitter();
                if (has) {
                    ranges = mgr.getCarrierFrequencies();
                }
            }
        } catch (Throwable ignored) {
        }
        this.irManager = mgr;
        this.coMatIr = has;
        this.daiTanSo = ranges;
    }

    public boolean coMatHongNgoai() {
        return coMatIr && irManager != null;
    }

    public boolean hoTroTanSo(int freqHz) {
        if (!coMatHongNgoai() || daiTanSo == null || daiTanSo.length == 0) return false;
        for (ConsumerIrManager.CarrierFrequencyRange r : daiTanSo) {
            if (freqHz >= r.getMinFrequency() && freqHz <= r.getMaxFrequency()) {
                return true;
            }
        }
        return false;
    }

    public String moTaDaiTanSo() {
        if (!coMatHongNgoai()) return "Không có mắt hồng ngoại trên thiết bị này";
        if (daiTanSo == null || daiTanSo.length == 0) return "Không đọc được dải tần số sóng mang";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < daiTanSo.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(daiTanSo[i].getMinFrequency())
              .append("–")
              .append(daiTanSo[i].getMaxFrequency())
              .append(" Hz");
        }
        return sb.toString();
    }

    public IrTransmitLog phatNutLenh(String hangVaMau, IrCommandEntry entry) {
        if (entry == null) {
            return new IrTransmitLog("Không rõ", hangVaMau, IrProtocol.NEC, 0, 0, null, null, 0, null,
                    coMatHongNgoai(), false, false, "Nút lệnh trống.");
        }
        if (!entry.coDuLieuPhat()) {
            return new IrTransmitLog(entry.tenNut, hangVaMau, entry.giaoThuc, entry.giaoThuc.soBit,
                    entry.tanSoHz, entry.diaChi, entry.maLenh, entry.soLanLap, null,
                    coMatHongNgoai(), hoTroTanSo(entry.tanSoHz), false,
                    "Nút đang ở trạng thái " + entry.trangThai + " (chưa có mã). Hãy mở tab Dò mã.");
        }
        try {
            if (entry.giaoThuc == IrProtocol.RAW) {
                return phatMangTiming(entry.tenNut, hangVaMau, IrProtocol.RAW, 0, entry.tanSoHz,
                        null, null, entry.soLanLap, entry.rawPatternUs);
            }
            if (entry.giaoThuc == IrProtocol.PRONTO) {
                RawProntoParser.ParsedSignal parsed = RawProntoParser.parseProntoHex(entry.prontoHex, entry.soLanLap);
                return phatMangTiming(entry.tenNut, hangVaMau, IrProtocol.PRONTO, 0, parsed.tanSoHz,
                        null, null, entry.soLanLap, parsed.patternUs);
            }
            return phatGiaoThuc(entry.tenNut, hangVaMau, entry.giaoThuc, entry.tanSoHz,
                    entry.diaChi, entry.maLenh, entry.soLanLap);
        } catch (Exception e) {
            return new IrTransmitLog(entry.tenNut, hangVaMau, entry.giaoThuc, entry.giaoThuc.soBit,
                    entry.tanSoHz, entry.diaChi, entry.maLenh, entry.soLanLap, null,
                    coMatHongNgoai(), hoTroTanSo(entry.tanSoHz), false,
                    "Lỗi mã hóa: " + e.getMessage());
        }
    }

    public IrTransmitLog phatGiaoThuc(
            String tenNut, String hangVaMau, IrProtocol protocol, int tanSoHz,
            int diaChi, int maLenh, int soLanLap
    ) {
        try {
            int[] patternUs = UniversalIrEncoder.encode(protocol, diaChi, maLenh, soLanLap);
            return phatMangTiming(tenNut, hangVaMau, protocol, protocol.soBit, tanSoHz,
                    diaChi, maLenh, soLanLap, patternUs);
        } catch (Exception e) {
            return new IrTransmitLog(tenNut, hangVaMau, protocol, protocol.soBit, tanSoHz,
                    diaChi, maLenh, soLanLap, null, coMatHongNgoai(), hoTroTanSo(tanSoHz),
                    false, "Lỗi tạo xung: " + e.getMessage());
        }
    }

    public IrTransmitLog phatMangTiming(
            String tenNut, String hangVaMau, IrProtocol protocol, int soBit, int tanSoHz,
            Integer diaChi, Integer maLenh, int soLanLap, int[] patternUs
    ) {
        boolean hasIr = coMatHongNgoai();
        boolean freqOk = hoTroTanSo(tanSoHz);

        if (!hasIr) {
            return new IrTransmitLog(tenNut, hangVaMau, protocol, soBit, tanSoHz,
                    diaChi, maLenh, soLanLap, patternUs, false, false, false,
                    "Không có mắt hồng ngoại (ConsumerIrManager.hasIrEmitter = false)");
        }
        if (patternUs == null || patternUs.length < 2) {
            return new IrTransmitLog(tenNut, hangVaMau, protocol, soBit, tanSoHz,
                    diaChi, maLenh, soLanLap, patternUs, true, freqOk, false,
                    "Mảng xung (µs) không hợp lệ.");
        }
        try {
            irManager.transmit(tanSoHz, patternUs);
            String msg = freqOk
                    ? String.format(Locale.US, "Đã phát thành công (%d xung @ %d Hz)", patternUs.length, tanSoHz)
                    : String.format(Locale.US, "Đã gọi phát (%d xung @ %d Hz) — CẢNH BÁO: tần số ngoài dải phần cứng!", patternUs.length, tanSoHz);
            return new IrTransmitLog(tenNut, hangVaMau, protocol, soBit, tanSoHz,
                    diaChi, maLenh, soLanLap, patternUs, true, freqOk, true, msg);
        } catch (Throwable t) {
            return new IrTransmitLog(tenNut, hangVaMau, protocol, soBit, tanSoHz,
                    diaChi, maLenh, soLanLap, patternUs, true, freqOk, false,
                    "Lỗi phát phần cứng: " + t.getMessage());
        }
    }
}
