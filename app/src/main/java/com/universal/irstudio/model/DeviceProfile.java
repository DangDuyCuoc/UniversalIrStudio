package com.universal.irstudio.model;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Hồ sơ một thiết bị hồng ngoại (TV, Amply/AV, Điều hòa, Đầu phát, Quạt...).
 */
public class DeviceProfile {
    public String id;
    public String hang;
    public String loaiThietBi;
    public String mauMay;
    public IrProtocol giaoThucMacDinh;
    public int tanSoMacDinhHz;
    public String ghiChu;
    public boolean laHoSoNhapNgoai;
    public final List<IrCommandEntry> danhSachNut = new ArrayList<>();

    public String tieuDeHienThi() {
        return hang + " • " + mauMay;
    }

    public int demDaXacMinh() {
        int c = 0;
        for (IrCommandEntry e : danhSachNut) {
            if (e.daXacMinh) c++;
        }
        return c;
    }

    public static DeviceProfile fromJson(JSONObject obj, boolean imported) throws JSONException {
        DeviceProfile d = new DeviceProfile();
        d.id = obj.optString("id", "custom_" + System.currentTimeMillis());
        d.hang = obj.optString("hang", obj.optString("brand", "Tùy chỉnh"));
        d.loaiThietBi = obj.optString("loaiThietBi", obj.optString("category", "Amply / AV"));
        d.mauMay = obj.optString("mauMay", obj.optString("remoteModel", obj.optString("targetSystem", "Hồ sơ nhập")));
        String proto = obj.optString("giaoThucMacDinh", obj.optString("defaultProtocol", "NEC"));
        d.giaoThucMacDinh = IrProtocol.fromCode(proto);
        d.tanSoMacDinhHz = obj.optInt("tanSoMacDinhHz", obj.optInt("defaultCarrierHz", d.giaoThucMacDinh.tanSoMacDinhHz));
        d.ghiChu = obj.optString("ghiChu", obj.optString("notes", ""));
        d.laHoSoNhapNgoai = imported;

        JSONArray arr = obj.optJSONArray("danhSachNut");
        if (arr == null) arr = obj.optJSONArray("buttons");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                d.danhSachNut.add(IrCommandEntry.fromJson(arr.getJSONObject(i)));
            }
        }
        return d;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("hang", hang);
        o.put("loaiThietBi", loaiThietBi);
        o.put("mauMay", mauMay);
        o.put("giaoThucMacDinh", giaoThucMacDinh.name());
        o.put("tanSoMacDinhHz", tanSoMacDinhHz);
        o.put("ghiChu", ghiChu != null ? ghiChu : "");
        JSONArray arr = new JSONArray();
        for (IrCommandEntry e : danhSachNut) {
            arr.put(e.toJson());
        }
        o.put("danhSachNut", arr);
        return o;
    }
}
