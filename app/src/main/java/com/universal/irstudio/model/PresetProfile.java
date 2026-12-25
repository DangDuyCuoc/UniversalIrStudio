package com.universal.irstudio.model;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Một bộ mẫu thiết bị (PresetProfile) dùng cho chế độ Thử bộ mẫu nhanh kiểu Điều khiển Mi.
 * Mọi bộ mẫu nạp sẵn đều mang trạng thái ĐỀ XUẤT (daXacMinh = false) cho đến khi thử thực tế.
 */
public class PresetProfile {
    public String id;
    public String tenMau;
    public String loaiThietBi;
    public IrProtocol giaoThuc;
    public int carrierHz;
    public int diaChi;
    public String nutKiemTra;
    public String nutKiemTraPhu;
    public String trangThai;
    public boolean daXacMinh;
    public String ghiChu;
    public final List<IrCommandEntry> danhSachNut = new ArrayList<>();

    public IrCommandEntry timNut(String maNut) {
        if (maNut == null) return null;
        for (IrCommandEntry e : danhSachNut) {
            if (maNut.equalsIgnoreCase(e.maNut)) return e;
        }
        return danhSachNut.isEmpty() ? null : danhSachNut.get(0);
    }

    public String tomTatThongSo() {
        return String.format(Locale.US, "%s • %d Hz • Địa chỉ: %d (0x%02X)",
                giaoThuc.tenHienThi, carrierHz, diaChi, diaChi);
    }

    /**
     * Áp toàn bộ nút của bộ mẫu vào hồ sơ thiết bị đang chọn.
     * Chỉ nút kiểm tra vừa xác nhận phản hồi thật mới đánh dấu ĐÃ XÁC MINH; các nút còn lại đặt ĐỀ XUẤT.
     */
    public int apVaoThietBi(DeviceProfile target, String maNutDaXacNhan) {
        if (target == null) return 0;
        target.giaoThucMacDinh = giaoThuc;
        target.tanSoMacDinhHz = carrierHz;
        int count = 0;

        for (IrCommandEntry src : danhSachNut) {
            IrCommandEntry matched = null;
            for (IrCommandEntry dst : target.danhSachNut) {
                if (dst.maNut != null && dst.maNut.equalsIgnoreCase(src.maNut)) {
                    matched = dst;
                    break;
                }
            }
            if (matched == null) {
                matched = new IrCommandEntry();
                matched.maNut = src.maNut;
                matched.tenNut = src.tenNut;
                matched.nhom = src.nhom;
                target.danhSachNut.add(matched);
            }
            matched.giaoThuc = src.giaoThuc;
            matched.tanSoHz = src.tanSoHz;
            matched.diaChi = src.diaChi;
            matched.maLenh = src.maLenh;
            matched.soLanLap = src.soLanLap;
            matched.rawPatternUs = null;
            matched.prontoHex = null;
            boolean verifiedNow = maNutDaXacNhan != null && maNutDaXacNhan.equalsIgnoreCase(src.maNut);
            matched.daXacMinh = verifiedNow;
            matched.trangThai = verifiedNow
                    ? IrCommandEntry.TRANG_THAI_DA_XAC_MINH
                    : IrCommandEntry.TRANG_THAI_DE_XUAT;
            matched.ghiChu = "Áp từ " + tenMau;
            count++;
        }
        return count;
    }

    /**
     * Tạo ngay một hồ sơ thiết bị mới từ bộ mẫu vừa dò khớp để lưu vào danh sách Remote của người dùng.
     */
    public DeviceProfile taoHoSoMoi(String tenTuyChinh, String maNutDaXacNhan) {
        DeviceProfile d = new DeviceProfile();
        d.id = "saved_" + System.currentTimeMillis();
        d.hang = "Đã lưu";
        d.loaiThietBi = loaiThietBi != null ? loaiThietBi : "TV";
        d.mauMay = (tenTuyChinh != null && !tenTuyChinh.trim().isEmpty()) ? tenTuyChinh.trim() : tenMau;
        d.giaoThucMacDinh = giaoThuc;
        d.tanSoMacDinhHz = carrierHz;
        d.ghiChu = "Lưu từ Preset Bank: " + tenMau;
        d.laHoSoNhapNgoai = true;
        apVaoThietBi(d, maNutDaXacNhan);
        return d;
    }

    public static PresetProfile fromJson(JSONObject o) throws JSONException {
        PresetProfile p = new PresetProfile();
        p.id = o.getString("id");
        p.tenMau = o.getString("tenMau");
        p.loaiThietBi = o.optString("loaiThietBi", "Quạt");
        p.giaoThuc = IrProtocol.fromCode(o.optString("giaoThuc", "NEC"));
        p.carrierHz = o.optInt("carrierHz", p.giaoThuc.tanSoMacDinhHz);
        p.diaChi = o.optInt("diaChi", 0);
        p.nutKiemTra = o.optString("nutKiemTra", "POWER");
        p.nutKiemTraPhu = o.optString("nutKiemTraPhu", "SWING");
        p.daXacMinh = false;
        p.trangThai = o.optString("trangThai", IrCommandEntry.TRANG_THAI_DE_XUAT);
        p.ghiChu = o.optString("ghiChu", "");

        JSONArray arr = o.optJSONArray("danhSachNut");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                p.danhSachNut.add(IrCommandEntry.fromJson(arr.getJSONObject(i)));
            }
        }
        return p;
    }
}
