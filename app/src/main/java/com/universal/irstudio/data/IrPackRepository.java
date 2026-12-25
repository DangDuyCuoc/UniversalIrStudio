package com.universal.irstudio.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.universal.irstudio.model.DeviceProfile;
import com.universal.irstudio.model.PackIndexEntry;
import com.universal.irstudio.model.PresetProfile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * Quản lý kho mã hồng ngoại offline theo cơ chế tải lười (lazy-load):
 * - Khởi động chỉ đọc assets/ir_packs/index.json (nhẹ).
 * - Chỉ giải nén file .json.gz tương ứng khi người dùng chọn hãng/loại thiết bị hoặc mở Preset Bank.
 * - Lưu hồ sơ đã chỉnh sửa/xác minh, hồ sơ nhập ngoài và danh sách Yêu thích trong bộ nhớ ứng dụng.
 */
public class IrPackRepository {
    private static final String ASSET_DIR = "ir_packs";
    private static final String INDEX_FILE = "ir_packs/index.json";
    private static final String PRESET_BANK_FILE = "ir_packs/preset_bank.json.gz";
    private static final String PREFS_NAME = "universal_ir_prefs";
    private static final String KEY_FAVORITES = "favorite_device_ids";

    private final Context context;
    private final SharedPreferences prefs;
    private final List<PackIndexEntry> indexList = new ArrayList<>();
    private final Map<String, List<DeviceProfile>> packCache = new HashMap<>();
    private final List<DeviceProfile> importedProfiles = new ArrayList<>();
    private final Set<String> favoriteIds = new HashSet<>();
    private List<PresetProfile> allPresetsCache = null;

    public IrPackRepository(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        favoriteIds.addAll(prefs.getStringSet(KEY_FAVORITES, new HashSet<>()));
        loadIndexOnly();
        loadImportedProfiles();
    }

    public List<PresetProfile> loadPresetsByCategory(String category) {
        if (allPresetsCache == null) {
            List<PresetProfile> list = new ArrayList<>();
            try (InputStream raw = context.getAssets().open(PRESET_BANK_FILE);
                 GZIPInputStream gz = new GZIPInputStream(raw)) {
                JSONObject root = new JSONObject(readStream(gz));
                JSONArray arr = root.getJSONArray("presetBank");
                for (int i = 0; i < arr.length(); i++) {
                    list.add(PresetProfile.fromJson(arr.getJSONObject(i)));
                }
            } catch (Exception ignored) {
            }
            allPresetsCache = list;
        }
        if (category == null || category.isEmpty() || "Tất cả".equals(category)) {
            return new ArrayList<>(allPresetsCache);
        }
        List<PresetProfile> filtered = new ArrayList<>();
        for (PresetProfile p : allPresetsCache) {
            if (category.equalsIgnoreCase(p.loaiThietBi)) {
                filtered.add(p);
            }
        }
        return filtered;
    }

    private void loadIndexOnly() {
        indexList.clear();
        try {
            String text = readStream(context.getAssets().open(INDEX_FILE));
            JSONObject root = new JSONObject(text);
            JSONArray arr = root.getJSONArray("goiMa");
            for (int i = 0; i < arr.length(); i++) {
                indexList.add(PackIndexEntry.fromJson(arr.getJSONObject(i)));
            }
        } catch (Exception ignored) {
        }
    }

    public List<PackIndexEntry> getPackIndex() {
        return indexList;
    }

    /**
     * Tải lười (lazy-load) một gói hãng .json.gz vào RAM chỉ khi cần dùng.
     */
    public List<DeviceProfile> loadPackLazy(PackIndexEntry entry) {
        if (entry == null) return new ArrayList<>();
        if (packCache.containsKey(entry.maGoi)) {
            return packCache.get(entry.maGoi);
        }
        List<DeviceProfile> devices = new ArrayList<>();
        try (InputStream rawIs = context.getAssets().open(ASSET_DIR + "/" + entry.tepNen);
             GZIPInputStream gzIs = new GZIPInputStream(rawIs)) {
            String jsonText = readStream(gzIs);
            JSONObject root = new JSONObject(jsonText);
            JSONArray arr = root.getJSONArray("thietBi");
            for (int i = 0; i < arr.length(); i++) {
                DeviceProfile d = DeviceProfile.fromJson(arr.getJSONObject(i), false);
                // Nếu người dùng đã lưu bản chỉnh sửa/xác minh của thiết bị này, ưu tiên bản đã lưu
                DeviceProfile override = loadUserOverride(d.id);
                devices.add(override != null ? override : d);
            }
        } catch (Exception ignored) {
        }
        packCache.put(entry.maGoi, devices);
        return devices;
    }

    public List<DeviceProfile> searchDevices(String categoryFilter, String keyword, boolean onlyFavorites) {
        List<DeviceProfile> result = new ArrayList<>();
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        boolean allCat = (categoryFilter == null || categoryFilter.isEmpty() || "Tất cả".equals(categoryFilter));

        // 1. Hồ sơ nhập ngoài
        for (DeviceProfile d : importedProfiles) {
            if (matches(d, allCat, categoryFilter, kw, onlyFavorites)) {
                result.add(d);
            }
        }

        // 2. Chỉ giải nén các gói hãng khớp danh mục hoặc từ khóa
        for (PackIndexEntry entry : indexList) {
            if (!allCat && !entry.loaiThietBi.contains(categoryFilter)) {
                continue;
            }
            List<DeviceProfile> packDevices = loadPackLazy(entry);
            for (DeviceProfile d : packDevices) {
                if (matches(d, allCat, categoryFilter, kw, onlyFavorites)) {
                    result.add(d);
                }
            }
        }
        return result;
    }

    private boolean matches(DeviceProfile d, boolean allCat, String cat, String kw, boolean onlyFav) {
        if (onlyFav && !isFavorite(d.id)) return false;
        if (!allCat && !cat.equals(d.loaiThietBi)) return false;
        if (kw.isEmpty()) return true;
        return d.hang.toLowerCase().contains(kw)
                || d.mauMay.toLowerCase().contains(kw)
                || d.loaiThietBi.toLowerCase().contains(kw);
    }

    public boolean isFavorite(String deviceId) {
        return favoriteIds.contains(deviceId);
    }

    public void toggleFavorite(String deviceId) {
        if (favoriteIds.contains(deviceId)) {
            favoriteIds.remove(deviceId);
        } else {
            favoriteIds.add(deviceId);
        }
        prefs.edit().putStringSet(KEY_FAVORITES, new HashSet<>(favoriteIds)).apply();
    }

    public boolean saveDeviceProfile(DeviceProfile profile) {
        try {
            File dir = new File(context.getFilesDir(), profile.laHoSoNhapNgoai ? "imported_profiles" : "user_overrides");
            if (!dir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
            }
            File f = new File(dir, sanitizeFileName(profile.id) + ".json");
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(profile.toJson().toString(2).getBytes(StandardCharsets.UTF_8));
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public void saveNewCustomProfile(DeviceProfile profile) {
        profile.laHoSoNhapNgoai = true;
        importedProfiles.removeIf(p -> p.id.equals(profile.id));
        importedProfiles.add(0, profile);
        saveDeviceProfile(profile);
        if (!isFavorite(profile.id)) {
            toggleFavorite(profile.id);
        }
    }

    public boolean deleteCustomProfile(String deviceId) {
        if (deviceId == null) return false;
        boolean removed = importedProfiles.removeIf(p -> deviceId.equals(p.id));
        File f = new File(new File(context.getFilesDir(), "imported_profiles"), sanitizeFileName(deviceId) + ".json");
        if (f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            removed = true;
        }
        if (favoriteIds.remove(deviceId)) {
            prefs.edit().putStringSet(KEY_FAVORITES, new HashSet<>(favoriteIds)).apply();
        }
        return removed;
    }

    public DeviceProfile importProfileFromJsonString(String jsonText) throws Exception {
        JSONObject obj = new JSONObject(jsonText);
        DeviceProfile profile = DeviceProfile.fromJson(obj, true);
        if (profile.id == null || profile.id.trim().isEmpty()) {
            profile.id = "nhap_" + System.currentTimeMillis();
        }
        // Tránh trùng ID với hồ sơ nhập trước đó
        importedProfiles.removeIf(p -> p.id.equals(profile.id));
        importedProfiles.add(0, profile);
        saveDeviceProfile(profile);
        return profile;
    }

    private DeviceProfile loadUserOverride(String deviceId) {
        try {
            File f = new File(new File(context.getFilesDir(), "user_overrides"), sanitizeFileName(deviceId) + ".json");
            if (!f.exists() || f.length() == 0) return null;
            return DeviceProfile.fromJson(new JSONObject(readStream(new FileInputStream(f))), false);
        } catch (Exception e) {
            return null;
        }
    }

    private void loadImportedProfiles() {
        importedProfiles.clear();
        File dir = new File(context.getFilesDir(), "imported_profiles");
        if (!dir.exists() || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (!f.getName().endsWith(".json")) continue;
            try {
                importedProfiles.add(DeviceProfile.fromJson(new JSONObject(readStream(new FileInputStream(f))), true));
            } catch (Exception ignored) {
            }
        }
    }

    public File saveExportFile(String fileName, String content) throws Exception {
        File dir = context.getExternalFilesDir("xuat_du_lieu");
        if (dir == null) dir = new File(context.getFilesDir(), "xuat_du_lieu");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        File out = new File(dir, fileName);
        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
        return out;
    }

    private static String sanitizeFileName(String s) {
        return s.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private static String readStream(InputStream is) throws Exception {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        }
    }
}
