package com.universal.irstudio.model;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/**
 * Một nút lệnh hồng ngoại thuộc hồ sơ thiết bị.
 * Quy tắc chống bịa mã: mọi mã chưa thử thực tế bắt buộc daXacMinh = false.
 */
public class IrCommandEntry {
    public static final String TRANG_THAI_CHUA_XAC_MINH = "CHƯA XÁC MINH";
    public static final String TRANG_THAI_DE_XUAT = "ĐỀ XUẤT";
    public static final String TRANG_THAI_DA_XAC_MINH = "ĐÃ XÁC MINH";

    public String maNut;
    public String tenNut;
    public String nhom;
    public IrProtocol giaoThuc;
    public int tanSoHz;
    public Integer diaChi;
    public Integer maLenh;
    public int soLanLap;
    public int[] rawPatternUs;
    public String prontoHex;
    public boolean daXacMinh;
    public String trangThai;
    public String ghiChu;

    public boolean coDuLieuPhat() {
        if (giaoThuc == IrProtocol.RAW) {
            return rawPatternUs != null && rawPatternUs.length >= 2;
        }
        if (giaoThuc == IrProtocol.PRONTO) {
            return prontoHex != null && !prontoHex.trim().isEmpty();
        }
        return diaChi != null && maLenh != null;
    }

    public String tomTatNgan() {
        if (!coDuLieuPhat()) {
            return trangThai + " (chưa có mã)";
        }
        if (giaoThuc == IrProtocol.RAW) {
            return String.format(Locale.US, "%s • RAW %d Hz (%d xung)", trangThai, tanSoHz, rawPatternUs.length);
        }
        if (giaoThuc == IrProtocol.PRONTO) {
            return trangThai + " • Pronto HEX";
        }
        return String.format(Locale.US, "%s • %s • ĐC=%d(0x%X) • Lệnh=%d(0x%X)",
                trangThai, giaoThuc.name(), diaChi, diaChi, maLenh, maLenh);
    }

    public static IrCommandEntry fromJson(JSONObject obj) throws JSONException {
        IrCommandEntry e = new IrCommandEntry();
        e.maNut = obj.optString("maNut", obj.optString("id", "NUT"));
        e.tenNut = obj.optString("tenNut", obj.optString("label", e.maNut));
        e.nhom = obj.optString("nhom", obj.optString("group", "CHUNG"));

        String protoStr = obj.optString("giaoThuc", obj.optString("protocol", "NEC"));
        if ("SIRC".equalsIgnoreCase(protoStr)) {
            int bits = obj.optInt("bits", 12);
            if (bits == 15) protoStr = "SIRC_15";
            else if (bits == 20) protoStr = "SIRC_20";
            else protoStr = "SIRC_12";
        }
        e.giaoThuc = IrProtocol.fromCode(protoStr);
        e.tanSoHz = obj.optInt("tanSoHz", obj.optInt("carrierHz", e.giaoThuc.tanSoMacDinhHz));

        if (!obj.isNull("diaChi")) e.diaChi = obj.optInt("diaChi");
        else if (!obj.isNull("address")) e.diaChi = obj.optInt("address");

        if (!obj.isNull("maLenh")) e.maLenh = obj.optInt("maLenh");
        else if (!obj.isNull("command")) e.maLenh = obj.optInt("command");

        e.soLanLap = Math.max(1, obj.optInt("soLanLap", obj.optInt("repeatCount", 2)));

        JSONArray rawArr = obj.optJSONArray("rawPatternUs");
        if (rawArr != null && rawArr.length() > 0) {
            e.rawPatternUs = new int[rawArr.length()];
            for (int i = 0; i < rawArr.length(); i++) {
                e.rawPatternUs[i] = rawArr.optInt(i, 0);
            }
        }
        e.prontoHex = obj.isNull("prontoHex") ? null : obj.optString("prontoHex", null);

        boolean verified = obj.optBoolean("daXacMinh", obj.optBoolean("verified", false));
        String status = obj.optString("trangThai", "");
        if (status.isEmpty()) {
            String engStatus = obj.optString("status", "");
            if ("VERIFIED".equalsIgnoreCase(engStatus) && verified) status = TRANG_THAI_DA_XAC_MINH;
            else if ("CANDIDATE".equalsIgnoreCase(engStatus)) status = TRANG_THAI_DE_XUAT;
            else status = e.coDuLieuPhat() ? TRANG_THAI_DE_XUAT : TRANG_THAI_CHUA_XAC_MINH;
        }
        e.daXacMinh = verified && TRANG_THAI_DA_XAC_MINH.equals(status);
        e.trangThai = e.daXacMinh ? TRANG_THAI_DA_XAC_MINH : status;
        e.ghiChu = obj.optString("ghiChu", obj.optString("notes", ""));
        return e;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("maNut", maNut);
        o.put("tenNut", tenNut);
        o.put("nhom", nhom);
        o.put("giaoThuc", giaoThuc.name());
        o.put("tanSoHz", tanSoHz);
        o.put("diaChi", diaChi != null ? diaChi : JSONObject.NULL);
        o.put("maLenh", maLenh != null ? maLenh : JSONObject.NULL);
        o.put("soLanLap", soLanLap);
        if (rawPatternUs != null && rawPatternUs.length > 0) {
            JSONArray a = new JSONArray();
            for (int v : rawPatternUs) a.put(v);
            o.put("rawPatternUs", a);
        } else {
            o.put("rawPatternUs", JSONObject.NULL);
        }
        o.put("prontoHex", prontoHex != null ? prontoHex : JSONObject.NULL);
        o.put("daXacMinh", daXacMinh && TRANG_THAI_DA_XAC_MINH.equals(trangThai));
        o.put("trangThai", trangThai);
        o.put("ghiChu", ghiChu != null ? ghiChu : "");
        return o;
    }
}
