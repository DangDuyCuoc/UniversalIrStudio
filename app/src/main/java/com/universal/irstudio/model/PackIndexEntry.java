package com.universal.irstudio.model;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Mục chỉ mục siêu nhẹ trong assets/ir_packs/index.json giúp liệt kê hãng/loại mà chưa cần giải nén gói .json.gz.
 */
public class PackIndexEntry {
    public String maGoi;
    public String hang;
    public String tepNen;
    public int soThietBi;
    public final List<String> loaiThietBi = new ArrayList<>();
    public final List<String> giaoThuc = new ArrayList<>();
    public String moTa;

    public static PackIndexEntry fromJson(JSONObject o) throws JSONException {
        PackIndexEntry e = new PackIndexEntry();
        e.maGoi = o.getString("maGoi");
        e.hang = o.getString("hang");
        e.tepNen = o.getString("tepNen");
        e.soThietBi = o.optInt("soThietBi", 0);
        e.moTa = o.optString("moTa", "");
        JSONArray cats = o.optJSONArray("loaiThietBi");
        if (cats != null) {
            for (int i = 0; i < cats.length(); i++) e.loaiThietBi.add(cats.getString(i));
        }
        JSONArray protos = o.optJSONArray("giaoThuc");
        if (protos != null) {
            for (int i = 0; i < protos.length(); i++) e.giaoThuc.add(protos.getString(i));
        }
        return e;
    }
}
