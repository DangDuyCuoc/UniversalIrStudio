package com.universal.irstudio.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.universal.irstudio.data.IrPackRepository;
import com.universal.irstudio.ir.AutoScanController;
import com.universal.irstudio.ir.IrHardwareManager;
import com.universal.irstudio.ir.RawProntoParser;
import com.universal.irstudio.ir.UniversalIrEncoder;
import com.universal.irstudio.model.DeviceProfile;
import com.universal.irstudio.model.IrCommandEntry;
import com.universal.irstudio.model.IrProtocol;
import com.universal.irstudio.model.IrTransmitLog;
import com.universal.irstudio.model.PresetProfile;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Màn hình chính Universal IR Studio (100% tiếng Việt có dấu):
 * 4 tab: THIẾT BỊ | ĐIỀU KHIỂN | DÒ MÃ | DEBUG
 */
public class MainActivity extends Activity {

    private static final int MAX_LOGS = 150;
    private static final String[] DANH_MUC_THIET_BI = {
            "Tất cả", "Amply / AV", "TV", "Điều hòa", "Đầu phát", "Quạt"
    };

    private IrPackRepository repository;
    private IrHardwareManager hardware;
    private AutoScanController scanner;
    private Vibrator vibrator;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    // Header
    private View irLedView;
    private TextView headerStateTv;
    private final Button[] tabButtons = new Button[4];
    private final View[] tabViews = new View[4];

    // Tab 1: Thiết bị
    private Spinner devCategorySpinner;
    private EditText devSearchEt;
    private Button devFavFilterBtn;
    private boolean onlyFavorites = false;
    private LinearLayout devListContainer;

    // Tab 2: Điều khiển
    private TextView ctrlHeaderTv;
    private LinearLayout ctrlGridContainer;

    // Tab 3: Dò mã — Preset Bank đa loại thiết bị (mặc định) + Quét nâng cao (thu gọn)
    private Spinner presetCategorySpinner;
    private TextView presetCounterTv;
    private TextView presetTitleTv;
    private TextView presetMetaTv;
    private TextView presetNoteTv;
    private TextView presetFeedbackTv;
    private Button presetTestMainBtn;
    private Button presetTestSubBtn;
    private Button presetApplyBtn;
    private List<PresetProfile> presetBank = new ArrayList<>();
    private int presetIndex = 0;

    private Button toggleAdvancedScanBtn;
    private LinearLayout advancedScanContainer;
    private boolean advancedScanExpanded = false;

    private TextView scanDeviceTv;
    private Spinner scanButtonSpinner;
    private TextView scanButtonInfoTv;
    private Spinner scanProtocolSpinner;
    private EditText scanCarrierEt;
    private EditText scanRepeatEt;
    private EditText scanAddrStartEt;
    private EditText scanAddrEndEt;
    private EditText scanCmdStartEt;
    private EditText scanCmdEndEt;
    private EditText scanStepEt;
    private EditText scanDelayEt;
    private TextView scanStatusTv;
    private Button scanStartBtn;
    private Button scanPauseBtn;
    private Button scanStopBtn;

    private Spinner rawModeSpinner;
    private EditText rawCarrierEt;
    private EditText rawInputEt;

    // Tab 4: Debug
    private TextView debugHwTv;
    private TextView debugLastTv;
    private TextView debugLogTv;

    // Trạng thái hiện tại
    private DeviceProfile activeDevice;
    private IrTransmitLog lastLog;
    private final List<String> logLines = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        repository = new IrPackRepository(this);
        hardware = new IrHardwareManager(this);
        scanner = new AutoScanController(hardware);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);

        setupScannerListener();
        setContentView(buildRootView());

        refreshDeviceList();
        selectTab(0);
        updateHeaderStatus("Sẵn sàng");
        refreshDebugTab();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (scanner != null) scanner.dungHan();
    }

    private void setupScannerListener() {
        scanner.setListener(new AutoScanController.Listener() {
            @Override
            public void onBuocQuet(int buocHienTai, int tongBuoc, int diaChi, int maLenh, IrTransmitLog log) {
                recordLog(log, false);
                flashLed(log.thanhCong);
                updateHeaderStatus("Đang phát");
                if (scanStatusTv != null) {
                    scanStatusTv.setText(String.format(Locale.US,
                            "Bước %d/%d • Địa chỉ=%d (0x%02X) • Mã lệnh=%d (0x%02X) • %s",
                            buocHienTai, tongBuoc, diaChi, diaChi, maLenh, maLenh,
                            log.thanhCong ? "Đã phát" : "Lỗi"));
                }
            }

            @Override
            public void onDoiTrangThai(boolean dangChay, boolean dangTamDung, String trangThaiTv) {
                if (scanStatusTv != null) scanStatusTv.setText(trangThaiTv);
                if (scanStartBtn != null) scanStartBtn.setEnabled(!dangChay);
                if (scanPauseBtn != null) {
                    scanPauseBtn.setEnabled(dangChay);
                    scanPauseBtn.setText(dangTamDung ? "Tiếp tục" : "Tạm dừng");
                }
                if (scanStopBtn != null) scanStopBtn.setEnabled(dangChay);
                updateHeaderStatus(dangChay ? (dangTamDung ? "Tạm dừng" : "Đang phát") : "Sẵn sàng");
            }

            @Override
            public void onHoanTat(String tomTat) {
                Toast.makeText(MainActivity.this, tomTat, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private View buildRootView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0E1117"));
        root.setFitsSystemWindows(true);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(Color.parseColor("#0A0D12"));
        header.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 8));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        irLedView = new View(this);
        LinearLayout.LayoutParams ledLp = new LinearLayout.LayoutParams(UiKit.dp(this, 12), UiKit.dp(this, 12));
        ledLp.rightMargin = UiKit.dp(this, 8);
        irLedView.setLayoutParams(ledLp);
        irLedView.setBackground(UiKit.roundedRect(Color.parseColor("#334155"), Color.parseColor("#64748B"), 1, UiKit.dp(this, 6)));
        topRow.addView(irLedView);

        TextView titleTv = new TextView(this);
        titleTv.setText("Universal IR Studio");
        titleTv.setTextColor(Color.WHITE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        topRow.addView(titleTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        headerStateTv = new TextView(this);
        headerStateTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        topRow.addView(headerStateTv);
        header.addView(topRow);

        // 4-tab navigation bar
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tbLp.topMargin = UiKit.dp(this, 8);
        tabBar.setLayoutParams(tbLp);

        String[] tabNames = {"THIẾT BỊ", "ĐIỀU KHIỂN", "DÒ MÃ", "DEBUG"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(tabNames[i]);
            b.setAllCaps(false);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setPadding(0, 0, 0, 0);
            b.setMinHeight(0);
            b.setOnClickListener(v -> selectTab(idx));
            tabButtons[i] = b;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UiKit.dp(this, 36), 1f);
            lp.setMargins(UiKit.dp(this, 2), 0, UiKit.dp(this, 2), 0);
            tabBar.addView(b, lp);
        }
        header.addView(tabBar);
        root.addView(header);

        FrameLayout content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        tabViews[0] = buildDevicesTab();
        tabViews[1] = buildControlTab();
        tabViews[2] = buildScanTab();
        tabViews[3] = buildDebugTab();
        for (View v : tabViews) content.addView(v);

        return root;
    }

    private void selectTab(int index) {
        for (int i = 0; i < 4; i++) {
            tabViews[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
            boolean active = (i == index);
            tabButtons[i].setBackground(UiKit.roundedRect(
                    active ? Color.parseColor("#2563EB") : Color.parseColor("#181E29"),
                    active ? Color.parseColor("#60A5FA") : Color.parseColor("#2E3748"),
                    UiKit.dp(this, 1), UiKit.dp(this, 8)));
            tabButtons[i].setTextColor(active ? Color.WHITE : Color.parseColor("#94A3B8"));
        }
        if (index == 1) refreshControlTab();
        else if (index == 2) refreshScanTabDevice();
        else if (index == 3) refreshDebugTab();
    }

    // =========================================================================
    // TAB 1: CHỌN THIẾT BỊ ĐA HÃNG (TẢI LƯỜI GÓI .JSON.GZ)
    // =========================================================================
    private View buildDevicesTab() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 24));

        LinearLayout filterCard = UiKit.createCard(this);
        filterCard.addView(UiKit.cardTitle(this, "KHO THIẾT BỊ OFFLINE (TẢI LƯỜI THEO HÃNG)"));

        LinearLayout row1 = UiKit.newRow(this);
        devCategorySpinner = new Spinner(this);
        devCategorySpinner.setAdapter(UiKit.spinnerAdapter(this, DANH_MUC_THIET_BI));
        devCategorySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                refreshDeviceList();
            }
            @Override
            public void onNothingSelected(AdapterView<?> p) {}
        });
        devFavFilterBtn = UiKit.actionButton(this, "☆ Yêu thích", "#334155", v -> {
            onlyFavorites = !onlyFavorites;
            devFavFilterBtn.setText(onlyFavorites ? "★ Đang lọc yêu thích" : "☆ Yêu thích");
            devFavFilterBtn.setBackground(UiKit.roundedRect(
                    onlyFavorites ? Color.parseColor("#B45309") : Color.parseColor("#334155"),
                    Color.parseColor("#94A3B8"), 1, UiKit.dp(this, 8)));
            refreshDeviceList();
        });
        row1.addView(devCategorySpinner, UiKit.weightLp(this, 1.2f, 2));
        row1.addView(devFavFilterBtn, UiKit.weightLp(this, 1f, 2));
        filterCard.addView(row1);

        devSearchEt = UiKit.textInput(this, "Tìm nhanh theo hãng, mẫu máy, loại thiết bị...", "");
        devSearchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { refreshDeviceList(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = UiKit.dp(this, 8);
        filterCard.addView(devSearchEt, sLp);

        Button importBtn = UiKit.actionButton(this, "Nhập hồ sơ JSON có sẵn", "#0284C7", v -> showImportJsonDialog());
        filterCard.addView(importBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        container.addView(filterCard);

        devListContainer = new LinearLayout(this);
        devListContainer.setOrientation(LinearLayout.VERTICAL);
        container.addView(devListContainer);

        scroll.addView(container);
        return scroll;
    }

    private void refreshDeviceList() {
        if (devListContainer == null) return;
        devListContainer.removeAllViews();

        String cat = DANH_MUC_THIET_BI[Math.max(0, devCategorySpinner.getSelectedItemPosition())];
        String kw = devSearchEt != null ? devSearchEt.getText().toString() : "";
        List<DeviceProfile> list = repository.searchDevices(cat, kw, onlyFavorites);

        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Không tìm thấy thiết bị phù hợp.");
            empty.setTextColor(Color.parseColor("#94A3B8"));
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, UiKit.dp(this, 20), 0, 0);
            devListContainer.addView(empty);
            return;
        }

        for (final DeviceProfile d : list) {
            LinearLayout card = UiKit.createCard(this);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout infoCol = new LinearLayout(this);
            infoCol.setOrientation(LinearLayout.VERTICAL);

            TextView title = new TextView(this);
            title.setText(d.tieuDeHienThi() + (d.laHoSoNhapNgoai ? " [Đã nhập]" : ""));
            title.setTextColor(Color.WHITE);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            infoCol.addView(title);

            TextView sub = new TextView(this);
            sub.setText(String.format(Locale.US, "%s • %s • %d/%d nút đã xác minh",
                    d.loaiThietBi, d.giaoThucMacDinh.tenHienThi, d.demDaXacMinh(), d.danhSachNut.size()));
            sub.setTextColor(Color.parseColor("#94A3B8"));
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            infoCol.addView(sub);

            if (d.ghiChu != null && !d.ghiChu.isEmpty()) {
                TextView note = new TextView(this);
                note.setText(d.ghiChu);
                note.setTextColor(Color.parseColor("#64748B"));
                note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                infoCol.addView(note);
            }

            row.addView(infoCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            boolean isFav = repository.isFavorite(d.id);
            Button favBtn = UiKit.actionButton(this, isFav ? "★" : "☆", isFav ? "#B45309" : "#242C3A", v -> {
                repository.toggleFavorite(d.id);
                refreshDeviceList();
            });
            LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(UiKit.dp(this, 40), UiKit.dp(this, 36));
            fLp.leftMargin = UiKit.dp(this, 6);
            row.addView(favBtn, fLp);

            if (d.laHoSoNhapNgoai) {
                Button delBtn = UiKit.actionButton(this, "✕", "#991B1B", v -> confirmDeleteDevice(d));
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(UiKit.dp(this, 36), UiKit.dp(this, 36));
                dLp.leftMargin = UiKit.dp(this, 4);
                row.addView(delBtn, dLp);
            }

            card.addView(row);
            card.setOnClickListener(v -> {
                setActiveDevice(d);
                selectTab(1);
            });
            devListContainer.addView(card);
        }
    }

    private void showImportJsonDialog() {
        final EditText input = UiKit.textInput(this, "Dán nội dung JSON hồ sơ thiết bị (hỗ trợ cả file JSON của Sony RM-AAU135)...", "");
        input.setMinLines(6);
        input.setMaxLines(10);
        input.setGravity(Gravity.TOP | Gravity.START);

        new AlertDialog.Builder(this)
                .setTitle("Nhập hồ sơ thiết bị JSON")
                .setView(input)
                .setPositiveButton("Nhập hồ sơ", (d, w) -> {
                    try {
                        DeviceProfile p = repository.importProfileFromJsonString(input.getText().toString().trim());
                        setActiveDevice(p);
                        refreshDeviceList();
                        selectTab(1);
                        Toast.makeText(this, "Đã nhập thành công: " + p.tieuDeHienThi()
                                + " (" + p.danhSachNut.size() + " nút)", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Lỗi đọc JSON: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void setActiveDevice(DeviceProfile device) {
        this.activeDevice = device;
        refreshControlTab();
        refreshScanTabDevice();
    }

    // =========================================================================
    // TAB 2: BẢNG ĐIỀU KHIỂN ĐỘNG THEO THIẾT BỊ ĐANG CHỌN
    // =========================================================================
    private View buildControlTab() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 24));

        LinearLayout infoCard = UiKit.createCard(this);
        ctrlHeaderTv = new TextView(this);
        ctrlHeaderTv.setTextColor(Color.WHITE);
        ctrlHeaderTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        infoCard.addView(ctrlHeaderTv);
        container.addView(infoCard);

        ctrlGridContainer = new LinearLayout(this);
        ctrlGridContainer.setOrientation(LinearLayout.VERTICAL);
        container.addView(ctrlGridContainer);

        scroll.addView(container);
        return scroll;
    }

    private void refreshControlTab() {
        if (ctrlGridContainer == null) return;
        ctrlGridContainer.removeAllViews();

        if (activeDevice == null) {
            ctrlHeaderTv.setText("Chưa chọn thiết bị. Hãy chọn ở tab THIẾT BỊ hoặc vào tab DÒ MÃ để dò nhanh và lưu remote mới.");
            return;
        }

        ctrlHeaderTv.setText(String.format(Locale.US,
                "%s (%s) • %s • Đã xác minh %d/%d nút\nChạm: Phát  |  Giữ lâu nút: Gán lại mã",
                activeDevice.tieuDeHienThi(), activeDevice.loaiThietBi,
                activeDevice.giaoThucMacDinh.tenHienThi,
                activeDevice.demDaXacMinh(), activeDevice.danhSachNut.size()));

        // Thanh thao tác nhanh: Lưu / Đổi tên / Xóa remote đã lưu
        LinearLayout quickBar = UiKit.newRow(this);
        boolean isFav = repository.isFavorite(activeDevice.id);
        quickBar.addView(UiKit.actionButton(this, isFav ? "★ Yêu thích" : "☆ Yêu thích",
                isFav ? "#B45309" : "#242C3A", v -> {
                    repository.toggleFavorite(activeDevice.id);
                    refreshControlTab();
                    refreshDeviceList();
                }), UiKit.weightLp(this, 1f, 2));
        quickBar.addView(UiKit.actionButton(this, "Lưu bản riêng", "#0284C7",
                v -> showSaveDeviceAsDialog(activeDevice)), UiKit.weightLp(this, 1f, 2));
        if (activeDevice.laHoSoNhapNgoai) {
            quickBar.addView(UiKit.actionButton(this, "Xóa", "#991B1B",
                    v -> confirmDeleteDevice(activeDevice)), UiKit.weightLp(this, 0.65f, 2));
        }
        ctrlGridContainer.addView(quickBar);

        // Thân Remote tối giản (SolarCell Minimalist Style)
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setGravity(Gravity.CENTER_HORIZONTAL);
        shell.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 20), UiKit.dp(this, 18), UiKit.dp(this, 22));
        shell.setBackground(UiKit.roundedRect(
                Color.parseColor("#111419"), Color.parseColor("#2B3342"),
                UiKit.dp(this, 1), UiKit.dp(this, 28)));
        LinearLayout.LayoutParams shellLp = new LinearLayout.LayoutParams(
                UiKit.dp(this, 276), LinearLayout.LayoutParams.WRAP_CONTENT);
        shellLp.gravity = Gravity.CENTER_HORIZONTAL;
        shellLp.topMargin = UiKit.dp(this, 4);
        shellLp.bottomMargin = UiKit.dp(this, 12);

        List<IrCommandEntry> usedOnFace = new ArrayList<>();
        boolean isFanOrAc = "Quạt".equals(activeDevice.loaiThietBi) || "Điều hòa".equals(activeDevice.loaiThietBi);

        if (isFanOrAc) {
            // Giao diện tối giản cho Quạt / Điều hòa: Nút nguồn tròn đỏ lớn + lưới 2 cột viên thuốc
            IrCommandEntry pwr = findSmartKey(activeDevice, usedOnFace, "POWER", "ON/OFF", "BẬT", "NGUỒN", "AC_ON");
            if (pwr != null) {
                Button pwrBtn = makeCircleRemoteBtn(pwr, "POWER", "Nguồn", "I/O", 58, "#DC2626", "#991B1B");
                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(UiKit.dp(this, 58), UiKit.dp(this, 58));
                pLp.bottomMargin = UiKit.dp(this, 16);
                shell.addView(pwrBtn, pLp);
            }
            List<IrCommandEntry> rest = new ArrayList<>();
            for (IrCommandEntry e : activeDevice.danhSachNut) {
                if (!usedOnFace.contains(e)) rest.add(e);
            }
            for (int i = 0; i < rest.size(); i += 2) {
                LinearLayout r = UiKit.newRow(this);
                for (int c = 0; c < 2; c++) {
                    if (i + c < rest.size()) {
                        IrCommandEntry e = rest.get(i + c);
                        usedOnFace.add(e);
                        Button b = makePillRemoteBtn(e, e.tenNut, 44);
                        r.addView(b, UiKit.weightLp(this, 1f, 4));
                    } else {
                        r.addView(new View(this), UiKit.weightLp(this, 1f, 4));
                    }
                }
                shell.addView(r);
            }
        } else {
            // Giao diện tối giản đời mới kiểu Samsung SolarCell Remote (Smart TV / AV / Đầu phát)
            IrCommandEntry kPower = findSmartKey(activeDevice, usedOnFace, "POWER ON/OFF", "POWER TOGGLE", "POWER", "NGUỒN");
            IrCommandEntry kHome  = findSmartKey(activeDevice, usedOnFace, "HOME", "SMART", "HUB", "APPS", "INTERNET", "NETFLIX", "GUIDE", "TRANG CHỦ", "MENU", "SETUP");
            IrCommandEntry kMenu  = findSmartKey(activeDevice, usedOnFace, "MENU", "SETTINGS", "OPTION", "INFO", "OSD", "DISPLAY", "123", "TOOLS");
            IrCommandEntry kInput = findSmartKey(activeDevice, usedOnFace, "INPUT", "SOURCE", "HDMI", "AV", "TV/VIDEO", "ANT", "NGÕ VÀO");

            IrCommandEntry kUp    = findSmartKey(activeDevice, usedOnFace, "CURSOR UP", "UP", "LÊN");
            IrCommandEntry kDown  = findSmartKey(activeDevice, usedOnFace, "CURSOR DOWN", "DOWN", "XUỐNG");
            IrCommandEntry kLeft  = findSmartKey(activeDevice, usedOnFace, "CURSOR LEFT", "LEFT", "TRÁI");
            IrCommandEntry kRight = findSmartKey(activeDevice, usedOnFace, "CURSOR RIGHT", "RIGHT", "PHẢI");
            IrCommandEntry kOk    = findSmartKey(activeDevice, usedOnFace, "OK", "SELECT", "ENTER", "CHỌN");

            IrCommandEntry kBack  = findSmartKey(activeDevice, usedOnFace, "BACK", "RETURN", "EXIT", "QUAY LẠI");
            IrCommandEntry kPlay  = findSmartKey(activeDevice, usedOnFace, "PLAY/PAUSE", "PLAY", "PAUSE", "PHÁT");

            IrCommandEntry kVolUp = findSmartKey(activeDevice, usedOnFace, "VOLUME UP", "VOLUME +", "VOL+", "VOL UP", "ÂM LƯỢNG +");
            IrCommandEntry kVolDn = findSmartKey(activeDevice, usedOnFace, "VOLUME DOWN", "VOLUME -", "VOL-", "VOL DOWN", "ÂM LƯỢNG");
            IrCommandEntry kMute  = findSmartKey(activeDevice, usedOnFace, "MUTE", "MUTING", "TẮT TIẾNG");
            IrCommandEntry kChUp  = findSmartKey(activeDevice, usedOnFace, "CHANNEL UP", "CH+", "CH UP", "PRESET +", "KÊNH +", "NEXT");
            IrCommandEntry kChDn  = findSmartKey(activeDevice, usedOnFace, "CHANNEL DOWN", "CH-", "CH DOWN", "PRESET -", "KÊNH", "PREV");

            // Hàng 1: Nguồn (đỏ) | Menu | Ngõ vào
            LinearLayout topRow = UiKit.newRow(this);
            topRow.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams topRowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            topRowLp.bottomMargin = UiKit.dp(this, 18);
            topRow.addView(wrapCentered(makeCircleRemoteBtn(kPower, "POWER", "Nguồn", "I/O", 46, "#DC2626", "#991B1B")), UiKit.weightLp(this, 1f, 0));
            topRow.addView(wrapCentered(makeCircleRemoteBtn(kMenu, "MENU", "Menu", "☰", 44, "#1F2633", "#334155")), UiKit.weightLp(this, 1f, 0));
            topRow.addView(wrapCentered(makeCircleRemoteBtn(kInput, "INPUT", "Ngõ vào", "IN", 44, "#1F2633", "#334155")), UiKit.weightLp(this, 1f, 0));
            shell.addView(topRow, topRowLp);

            // Giữa: Vòng D-pad tròn tối giản (172dp x 172dp)
            FrameLayout dpad = new FrameLayout(this);
            int ringSz = UiKit.dp(this, 172);
            dpad.setBackground(UiKit.ovalShape(Color.parseColor("#181D26"), Color.parseColor("#334155"), UiKit.dp(this, 2)));
            LinearLayout.LayoutParams dpadLp = new LinearLayout.LayoutParams(ringSz, ringSz);
            dpadLp.bottomMargin = UiKit.dp(this, 18);

            int dirSz = UiKit.dp(this, 46);
            int okSz = UiKit.dp(this, 60);
            int pad = UiKit.dp(this, 6);

            FrameLayout.LayoutParams upLp = new FrameLayout.LayoutParams(dirSz, dirSz, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            upLp.topMargin = pad;
            dpad.addView(makeCircleRemoteBtn(kUp, "UP", "Lên", "▲", 46, "#181D26", "#2E3748"), upLp);

            FrameLayout.LayoutParams dnLp = new FrameLayout.LayoutParams(dirSz, dirSz, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            dnLp.bottomMargin = pad;
            dpad.addView(makeCircleRemoteBtn(kDown, "DOWN", "Xuống", "▼", 46, "#181D26", "#2E3748"), dnLp);

            FrameLayout.LayoutParams lfLp = new FrameLayout.LayoutParams(dirSz, dirSz, Gravity.START | Gravity.CENTER_VERTICAL);
            lfLp.leftMargin = pad;
            dpad.addView(makeCircleRemoteBtn(kLeft, "LEFT", "Trái", "◀", 46, "#181D26", "#2E3748"), lfLp);

            FrameLayout.LayoutParams rtLp = new FrameLayout.LayoutParams(dirSz, dirSz, Gravity.END | Gravity.CENTER_VERTICAL);
            rtLp.rightMargin = pad;
            dpad.addView(makeCircleRemoteBtn(kRight, "RIGHT", "Phải", "▶", 46, "#181D26", "#2E3748"), rtLp);

            FrameLayout.LayoutParams okLp = new FrameLayout.LayoutParams(okSz, okSz, Gravity.CENTER);
            dpad.addView(makeCircleRemoteBtn(kOk, "OK", "Chọn / OK", "OK", 60, "#262F3F", "#475569"), okLp);
            shell.addView(dpad, dpadLp);

            // Hàng Smart TV (3 nút tròn): Quay lại | Trang chủ | Phát/Tạm dừng
            LinearLayout smartRow = UiKit.newRow(this);
            smartRow.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams smartLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            smartLp.bottomMargin = UiKit.dp(this, 18);
            smartRow.addView(wrapCentered(makeCircleRemoteBtn(kBack, "BACK", "Quay lại", "↩", 46, "#1F2633", "#334155")), UiKit.weightLp(this, 1f, 0));
            smartRow.addView(wrapCentered(makeCircleRemoteBtn(kHome, "HOME", "Trang chủ (Home)", "⌂", 46, "#1F2633", "#334155")), UiKit.weightLp(this, 1f, 0));
            smartRow.addView(wrapCentered(makeCircleRemoteBtn(kPlay, "PLAY_PAUSE", "Phát / Tạm dừng", "▶❚❚", 46, "#1F2633", "#334155")), UiKit.weightLp(this, 1f, 0));
            shell.addView(smartRow, smartLp);

            // Hàng Rocker VOL (trái) | Tắt tiếng (giữa) | Rocker CH (phải)
            LinearLayout rockerRow = UiKit.newRow(this);
            rockerRow.setGravity(Gravity.CENTER_VERTICAL);
            rockerRow.addView(buildMinimalRocker("VOL", kVolUp, "VOL_UP", "Âm lượng +", "+", kVolDn, "VOL_DOWN", "Âm lượng −", "−"), UiKit.weightLp(this, 1f, 0));
            rockerRow.addView(wrapCentered(makeCircleRemoteBtn(kMute, "MUTE", "Tắt tiếng", "🔇", 46, "#1F2633", "#334155")), UiKit.weightLp(this, 0.9f, 0));
            rockerRow.addView(buildMinimalRocker("CH", kChUp, "CH_UP", "Kênh +", "▲", kChDn, "CH_DOWN", "Kênh −", "▼"), UiKit.weightLp(this, 1f, 0));
            shell.addView(rockerRow);
        }

        // Nhãn thương hiệu tối giản dưới đáy remote
        TextView brandFooter = new TextView(this);
        brandFooter.setText(activeDevice.hang.toUpperCase(Locale.ROOT));
        brandFooter.setTextColor(Color.parseColor("#64748B"));
        brandFooter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        brandFooter.setTypeface(Typeface.DEFAULT_BOLD);
        brandFooter.setGravity(Gravity.CENTER);
        brandFooter.setPadding(0, UiKit.dp(this, 14), 0, 0);
        shell.addView(brandFooter);

        ctrlGridContainer.addView(shell, shellLp);

        // Nút mở rộng thu gọn (chứa các nút còn lại để mặt trước luôn sạch tối giản)
        List<IrCommandEntry> extraBtns = new ArrayList<>();
        for (IrCommandEntry e : activeDevice.danhSachNut) {
            if (!usedOnFace.contains(e)) extraBtns.add(e);
        }
        if (!extraBtns.isEmpty()) {
            final LinearLayout extraBox = UiKit.createCard(this);
            extraBox.setVisibility(View.GONE);
            final Button toggleExtra = UiKit.actionButton(this,
                    "▸ Phím số & Nút mở rộng (" + extraBtns.size() + " nút khác)", "#1E293B", null);
            toggleExtra.setOnClickListener(v -> {
                boolean show = extraBox.getVisibility() != View.VISIBLE;
                extraBox.setVisibility(show ? View.VISIBLE : View.GONE);
                toggleExtra.setText((show ? "▾ Thu gọn nút mở rộng (" : "▸ Phím số & Nút mở rộng (")
                        + extraBtns.size() + " nút khác)");
            });
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(this, 40));
            tLp.bottomMargin = UiKit.dp(this, 6);
            ctrlGridContainer.addView(toggleExtra, tLp);

            int cols = 3;
            for (int i = 0; i < extraBtns.size(); i += cols) {
                LinearLayout row = UiKit.newRow(this);
                for (int c = 0; c < cols; c++) {
                    if (i + c < extraBtns.size()) {
                        row.addView(makePillRemoteBtn(extraBtns.get(i + c), extraBtns.get(i + c).tenNut, 38),
                                UiKit.weightLp(this, 1f, 2));
                    } else {
                        row.addView(new View(this), UiKit.weightLp(this, 1f, 2));
                    }
                }
                extraBox.addView(row);
            }
            ctrlGridContainer.addView(extraBox);
        }
    }

    private IrCommandEntry findSmartKey(DeviceProfile dev, List<IrCommandEntry> used, String... patterns) {
        for (String p : patterns) {
            for (IrCommandEntry e : dev.danhSachNut) {
                if (used.contains(e)) continue;
                String name = (e.tenNut + " " + e.maNut).toUpperCase(Locale.ROOT);
                if (name.contains(p.toUpperCase(Locale.ROOT))) {
                    used.add(e);
                    return e;
                }
            }
        }
        return null;
    }

    private LinearLayout wrapCentered(View child) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        box.addView(child);
        return box;
    }

    private LinearLayout buildMinimalRocker(
            String title,
            IrCommandEntry topKey, String topId, String topName, String topSym,
            IrCommandEntry botKey, String botId, String botName, String botSym
    ) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(UiKit.dp(this, 4), UiKit.dp(this, 4), UiKit.dp(this, 4), UiKit.dp(this, 4));
        col.setBackground(UiKit.roundedRect(Color.parseColor("#181D26"), Color.parseColor("#334155"),
                UiKit.dp(this, 1), UiKit.dp(this, 24)));

        Button topBtn = makeCircleRemoteBtn(topKey, topId, topName, topSym, 42, "#181D26", "#2E3748");
        TextView lbl = new TextView(this);
        lbl.setText(title);
        lbl.setTextColor(Color.parseColor("#94A3B8"));
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        lbl.setTypeface(Typeface.DEFAULT_BOLD);
        lbl.setGravity(Gravity.CENTER);
        lbl.setPadding(0, UiKit.dp(this, 2), 0, UiKit.dp(this, 2));
        Button botBtn = makeCircleRemoteBtn(botKey, botId, botName, botSym, 42, "#181D26", "#2E3748");

        col.addView(topBtn);
        col.addView(lbl);
        col.addView(botBtn);
        return wrapCentered(col);
    }

    private Button makeCircleRemoteBtn(
            final IrCommandEntry cmd, final String fallbackId, final String fallbackName,
            String symbol, int sizeDp, String bgHex, String pressHex
    ) {
        int sz = UiKit.dp(this, sizeDp);
        Button b = new Button(this);
        b.setText(symbol);
        b.setAllCaps(false);
        b.setIncludeFontPadding(false);
        b.setPadding(0, 0, 0, 0);
        b.setMinWidth(0);
        b.setMinHeight(0);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, symbol.length() > 2 ? 11f : 14f);
        boolean enabled = (cmd != null);
        b.setTextColor(enabled ? Color.WHITE : Color.parseColor("#64748B"));
        b.setBackground(UiKit.pressableOval(
                Color.parseColor(enabled ? bgHex : "#141820"),
                Color.parseColor(pressHex),
                Color.parseColor(enabled && cmd.daXacMinh ? "#22C55E" : "#334155"),
                UiKit.dp(this, 1)));
        b.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        if (cmd != null) {
            b.setOnClickListener(v -> triggerCommand(cmd));
            b.setOnLongClickListener(v -> {
                vibrateShort();
                showOverrideButtonDialog(cmd);
                return true;
            });
        } else {
            // Nút chưa có trong bộ mã: chạm hoặc giữ lâu để tạo & gán mã ngay!
            View.OnClickListener createAndBind = v -> {
                if (activeDevice == null) return;
                vibrateShort();
                IrCommandEntry created = new IrCommandEntry();
                created.maNut = fallbackId;
                created.tenNut = fallbackName;
                created.nhom = "ĐIỀU HƯỚNG";
                created.giaoThuc = activeDevice.giaoThucMacDinh;
                created.tanSoHz = activeDevice.tanSoMacDinhHz;
                // Tự lấy địa chỉ đang dùng của thiết bị để gán cực nhanh
                for (IrCommandEntry ex : activeDevice.danhSachNut) {
                    if (ex.diaChi != null) { created.diaChi = ex.diaChi; break; }
                }
                created.soLanLap = 2;
                created.daXacMinh = false;
                created.trangThai = IrCommandEntry.TRANG_THAI_CHUA_XAC_MINH;
                activeDevice.danhSachNut.add(created);
                showOverrideButtonDialog(created);
            };
            b.setOnClickListener(createAndBind);
            b.setOnLongClickListener(v -> { createAndBind.onClick(v); return true; });
        }
        return b;
    }

    private void confirmDeleteDevice(final DeviceProfile dev) {
        if (dev == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Xóa Remote đã lưu?")
                .setMessage("Bạn có chắc muốn xóa \"" + dev.mauMay + "\" khỏi danh sách không?")
                .setPositiveButton("Xóa ngay", (d, w) -> {
                    repository.deleteCustomProfile(dev.id);
                    if (activeDevice != null && activeDevice.id.equals(dev.id)) {
                        activeDevice = null;
                    }
                    refreshDeviceList();
                    refreshControlTab();
                    Toast.makeText(this, "Đã xóa remote \"" + dev.mauMay + "\".", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private Button makePillRemoteBtn(final IrCommandEntry cmd, String label, int heightDp) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setSingleLine(true);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setMinHeight(0);
        b.setMinimumHeight(UiKit.dp(this, heightDp));
        b.setPadding(UiKit.dp(this, 8), UiKit.dp(this, 4), UiKit.dp(this, 8), UiKit.dp(this, 4));
        b.setBackground(UiKit.pressableRect(
                Color.parseColor(cmd.daXacMinh ? "#14532D" : "#1D2430"),
                Color.parseColor("#334155"),
                Color.parseColor(cmd.daXacMinh ? "#22C55E" : "#3B475C"),
                UiKit.dp(this, 1), UiKit.dp(this, heightDp / 2)));
        b.setOnClickListener(v -> triggerCommand(cmd));
        b.setOnLongClickListener(v -> {
            vibrateShort();
            showOverrideButtonDialog(cmd);
            return true;
        });
        return b;
    }

    private void triggerCommand(IrCommandEntry cmd) {
        if (activeDevice == null || cmd == null) return;
        vibrateShort();
        updateHeaderStatus("Đang phát");
        IrTransmitLog log = hardware.phatNutLenh(activeDevice.tieuDeHienThi(), cmd);
        recordLog(log, true);
        flashLed(log.thanhCong);
        if (!log.thanhCong) {
            Toast.makeText(this, log.thongBao, Toast.LENGTH_SHORT).show();
        }
    }

    private void showSaveDeviceAsDialog(final DeviceProfile src) {
        final EditText nameEt = UiKit.textInput(this, "Ví dụ: TV Phòng khách", src.mauMay);
        new AlertDialog.Builder(this)
                .setTitle("Lưu thành Remote riêng của tôi")
                .setView(nameEt)
                .setPositiveButton("Lưu ngay", (d, w) -> {
                    try {
                        DeviceProfile copy = DeviceProfile.fromJson(src.toJson(), true);
                        copy.id = "saved_" + System.currentTimeMillis();
                        copy.hang = "Đã lưu";
                        String customName = nameEt.getText().toString().trim();
                        if (!customName.isEmpty()) copy.mauMay = customName;
                        repository.saveNewCustomProfile(copy);
                        setActiveDevice(copy);
                        refreshDeviceList();
                        Toast.makeText(this, "Đã lưu remote \"" + copy.mauMay + "\" vào mục Yêu thích!", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Lỗi lưu remote: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    /**
     * Hộp thoại Gán đè từng nút trên đúng giao thức + địa chỉ đã khớp (hoặc mở Quét nâng cao / Raw).
     */
    private void showOverrideButtonDialog(final IrCommandEntry cmd) {
        if (activeDevice == null || cmd == null) return;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 10), UiKit.dp(this, 16), UiKit.dp(this, 6));

        final IrProtocol proto = (cmd.giaoThuc == IrProtocol.RAW || cmd.giaoThuc == IrProtocol.PRONTO)
                ? activeDevice.giaoThucMacDinh : cmd.giaoThuc;
        final int freqHz = cmd.tanSoHz > 0 ? cmd.tanSoHz : activeDevice.tanSoMacDinhHz;
        final int defaultAddr = cmd.diaChi != null ? cmd.diaChi : 0;
        final int defaultCmd = cmd.maLenh != null ? cmd.maLenh : 0;

        TextView meta = new TextView(this);
        meta.setText(String.format(Locale.US,
                "Giao thức: %s • %d Hz\nTrạng thái hiện tại: %s",
                proto.tenHienThi, freqHz, cmd.tomTatNgan()));
        meta.setTextColor(Color.parseColor("#CBD5E1"));
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        meta.setPadding(0, 0, 0, UiKit.dp(this, 8));
        box.addView(meta);

        final EditText addrEt = UiKit.textInput(this, "vd: 0 hoặc 0x80", String.valueOf(defaultAddr));
        final EditText cmdEt = UiKit.textInput(this, "vd: 0..255 hoặc 0x12", String.valueOf(defaultCmd));

        LinearLayout inputRow = UiKit.newRow(this);
        inputRow.addView(UiKit.labeledField(this, "Địa chỉ (khóa sẵn)", addrEt), UiKit.weightLp(this, 1f, 2));
        inputRow.addView(UiKit.labeledField(this, "Mã lệnh (command)", cmdEt), UiKit.weightLp(this, 1f, 2));
        box.addView(inputRow);

        LinearLayout stepRow = UiKit.newRow(this);
        stepRow.addView(UiKit.actionButton(this, "−1 Lệnh", "#334155", v -> {
            int cur = Math.max(0, parseInt(cmdEt, 0) - 1);
            cmdEt.setText(String.valueOf(cur));
            testOverrideSingle(cmd, proto, freqHz, parseInt(addrEt, defaultAddr), cur);
        }), UiKit.weightLp(this, 1f, 2));
        stepRow.addView(UiKit.actionButton(this, "Phát thử", "#2563EB", v ->
                testOverrideSingle(cmd, proto, freqHz, parseInt(addrEt, defaultAddr), parseInt(cmdEt, 0))),
                UiKit.weightLp(this, 1.1f, 2));
        stepRow.addView(UiKit.actionButton(this, "+1 Lệnh", "#334155", v -> {
            int cur = Math.min(proto.lenhToiDa, parseInt(cmdEt, 0) + 1);
            cmdEt.setText(String.valueOf(cur));
            testOverrideSingle(cmd, proto, freqHz, parseInt(addrEt, defaultAddr), cur);
        }), UiKit.weightLp(this, 1f, 2));
        box.addView(stepRow);

        new AlertDialog.Builder(this)
                .setTitle("Gán lại nút: " + cmd.tenNut)
                .setView(box)
                .setPositiveButton("Lưu (Đã xác minh)", (d, w) -> {
                    int a = parseInt(addrEt, defaultAddr);
                    int c = parseInt(cmdEt, defaultCmd);
                    try {
                        UniversalIrEncoder.validate(proto, a, c);
                        cmd.giaoThuc = proto;
                        cmd.tanSoHz = freqHz;
                        cmd.diaChi = a;
                        cmd.maLenh = c;
                        cmd.rawPatternUs = null;
                        cmd.prontoHex = null;
                        cmd.daXacMinh = true;
                        cmd.trangThai = IrCommandEntry.TRANG_THAI_DA_XAC_MINH;
                        repository.saveDeviceProfile(activeDevice);
                        refreshControlTab();
                        Toast.makeText(this, "Đã lưu \"" + cmd.tenNut + "\" → ĐÃ XÁC MINH", Toast.LENGTH_SHORT).show();
                    } catch (Exception ex) {
                        Toast.makeText(this, ex.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNeutralButton("Quét nâng cao / Raw", (d, w) -> {
                    setAdvancedScanExpanded(true);
                    openCommandInScanTab(cmd);
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void testOverrideSingle(IrCommandEntry cmd, IrProtocol proto, int freqHz, int addr, int code) {
        vibrateShort();
        IrTransmitLog log = hardware.phatGiaoThuc(
                cmd.tenNut + " [Gán lẻ]", activeDevice.tieuDeHienThi(), proto, freqHz, addr, code, cmd.soLanLap);
        recordLog(log, true);
        flashLed(log.thanhCong);
        Toast.makeText(this, String.format(Locale.US, "ĐC=%d(0x%X) Lệnh=%d(0x%X): %s",
                addr, addr, code, code, log.thanhCong ? "Đã phát" : log.thongBao), Toast.LENGTH_SHORT).show();
    }

    private void openCommandInScanTab(IrCommandEntry target) {
        if (activeDevice == null) return;
        refreshScanTabDevice();
        for (int i = 0; i < activeDevice.danhSachNut.size(); i++) {
            if (activeDevice.danhSachNut.get(i) == target) {
                scanButtonSpinner.setSelection(i);
                break;
            }
        }
        selectTab(2);
    }

    // =========================================================================
    // TAB 3: THỬ BỘ MẪU NHANH (PRESET BANK) + QUÉT NÂNG CAO (THU GỌN)
    // =========================================================================
    private View buildScanTab() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 24));

        // ---------------------------------------------------------------------
        // CHẾ ĐỘ MẶC ĐỊNH: THỬ BỘ MẪU NHANH (KIỂU ĐIỀU KHIỂN MI)
        // ---------------------------------------------------------------------
        LinearLayout presetCard = UiKit.createCard(this);
        presetCard.addView(UiKit.cardTitle(this, "THỬ BỘ MẪU NHANH ĐA THIẾT BỊ (KIỂU ĐIỀU KHIỂN MI)"));

        presetCategorySpinner = new Spinner(this);
        presetCategorySpinner.setAdapter(UiKit.spinnerAdapter(this, DANH_MUC_THIET_BI));
        presetCategorySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                reloadPresetsForSelectedCategory();
            }
            @Override
            public void onNothingSelected(AdapterView<?> p) {}
        });
        presetCard.addView(UiKit.labeledField(this, "Loại thiết bị cần dò nhanh", presetCategorySpinner));

        presetCounterTv = new TextView(this);
        presetCounterTv.setTextColor(Color.parseColor("#38BDF8"));
        presetCounterTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        presetCounterTv.setTypeface(Typeface.DEFAULT_BOLD);
        presetCounterTv.setGravity(Gravity.CENTER);
        presetCard.addView(presetCounterTv);

        presetTitleTv = new TextView(this);
        presetTitleTv.setTextColor(Color.WHITE);
        presetTitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        presetTitleTv.setTypeface(Typeface.DEFAULT_BOLD);
        presetTitleTv.setGravity(Gravity.CENTER);
        presetTitleTv.setPadding(0, UiKit.dp(this, 4), 0, UiKit.dp(this, 2));
        presetCard.addView(presetTitleTv);

        presetMetaTv = new TextView(this);
        presetMetaTv.setTextColor(Color.parseColor("#CBD5E1"));
        presetMetaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        presetMetaTv.setGravity(Gravity.CENTER);
        presetCard.addView(presetMetaTv);

        presetNoteTv = new TextView(this);
        presetNoteTv.setTextColor(Color.parseColor("#94A3B8"));
        presetNoteTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        presetNoteTv.setGravity(Gravity.CENTER);
        presetNoteTv.setPadding(0, UiKit.dp(this, 2), 0, UiKit.dp(this, 10));
        presetCard.addView(presetNoteTv);

        // Nút phát thử chính lớn (Bật/Tắt)
        presetTestMainBtn = UiKit.actionButton(this, "Phát thử (Bật / Tắt)", "#16A34A", v -> testCurrentPreset(false));
        presetTestMainBtn.setMinimumHeight(UiKit.dp(this, 52));
        presetTestMainBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        LinearLayout.LayoutParams mainBtnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(this, 52));
        mainBtnLp.bottomMargin = UiKit.dp(this, 8);
        presetCard.addView(presetTestMainBtn, mainBtnLp);

        // Hàng nút phụ: Mẫu trước + Thử nút thứ 2 (Đảo gió)
        LinearLayout subTestRow = UiKit.newRow(this);
        subTestRow.addView(UiKit.actionButton(this, "← Mẫu trước", "#334155", v -> movePreset(-1, false)),
                UiKit.weightLp(this, 0.8f, 2));
        presetTestSubBtn = UiKit.actionButton(this, "Thử nút thứ 2 (Đảo gió)", "#0284C7", v -> testCurrentPreset(true));
        subTestRow.addView(presetTestSubBtn, UiKit.weightLp(this, 1.4f, 2));
        presetCard.addView(subTestRow);

        presetFeedbackTv = new TextView(this);
        presetFeedbackTv.setText("Hướng điện thoại vào quạt/thiết bị rồi bấm Phát thử (Bật / Tắt).");
        presetFeedbackTv.setTextColor(Color.parseColor("#93C5FD"));
        presetFeedbackTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        presetFeedbackTv.setGravity(Gravity.CENTER);
        presetFeedbackTv.setPadding(0, UiKit.dp(this, 6), 0, UiKit.dp(this, 8));
        presetCard.addView(presetFeedbackTv);

        // 2 nút phản hồi nhanh kiểu Mi Remote
        LinearLayout replyRow = UiKit.newRow(this);
        replyRow.addView(UiKit.actionButton(this, "Không phản hồi → Mẫu tiếp", "#B45309", v -> movePreset(1, true)),
                UiKit.weightLp(this, 1f, 2));
        presetApplyBtn = UiKit.actionButton(this, "Có phản hồi → Áp cả 6 nút", "#2563EB", v -> applyCurrentPresetToDevice());
        replyRow.addView(presetApplyBtn, UiKit.weightLp(this, 1f, 2));
        presetCard.addView(replyRow);

        container.addView(presetCard);

        // ---------------------------------------------------------------------
        // CHẾ ĐỘ NÂNG CAO: QUÉT DẢI & RAW / PRONTO (THU GỌN MẶC ĐỊNH)
        // ---------------------------------------------------------------------
        toggleAdvancedScanBtn = UiKit.actionButton(this, "▸ Quét nâng cao & Raw / Pronto (Nhấn để mở)", "#1E293B",
                v -> setAdvancedScanExpanded(!advancedScanExpanded));
        LinearLayout.LayoutParams togLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(this, 42));
        togLp.bottomMargin = UiKit.dp(this, 8);
        container.addView(toggleAdvancedScanBtn, togLp);

        advancedScanContainer = new LinearLayout(this);
        advancedScanContainer.setOrientation(LinearLayout.VERTICAL);
        advancedScanContainer.setVisibility(View.GONE);

        // Card 1: Chọn nút mục tiêu
        LinearLayout c1 = UiKit.createCard(this);
        c1.addView(UiKit.cardTitle(this, "1. THIẾT BỊ & NÚT ĐANG DÒ"));
        scanDeviceTv = new TextView(this);
        scanDeviceTv.setTextColor(Color.WHITE);
        scanDeviceTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        scanDeviceTv.setTypeface(Typeface.DEFAULT_BOLD);
        c1.addView(scanDeviceTv);

        scanButtonSpinner = new Spinner(this);
        scanButtonSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                refreshSelectedScanButton();
            }
            @Override
            public void onNothingSelected(AdapterView<?> p) {}
        });
        c1.addView(scanButtonSpinner);

        scanButtonInfoTv = new TextView(this);
        scanButtonInfoTv.setTextColor(Color.parseColor("#CBD5E1"));
        scanButtonInfoTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        scanButtonInfoTv.setPadding(0, UiKit.dp(this, 4), 0, 0);
        c1.addView(scanButtonInfoTv);
        advancedScanContainer.addView(c1);

        // Card 2: Tự động dò mã (Auto Scan) đa giao thức
        LinearLayout c2 = UiKit.createCard(this);
        c2.addView(UiKit.cardTitle(this, "2. QUÉT DẢI TỰ ĐỘNG AN TOÀN (ĐA GIAO THỨC)"));

        IrProtocol[] protos = IrProtocol.scanSupportedProtocols();
        String[] protoLabels = new String[protos.length];
        for (int i = 0; i < protos.length; i++) protoLabels[i] = protos[i].tenHienThi;

        scanProtocolSpinner = new Spinner(this);
        scanProtocolSpinner.setAdapter(UiKit.spinnerAdapter(this, protoLabels));
        scanProtocolSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                IrProtocol selected = IrProtocol.scanSupportedProtocols()[pos];
                if (scanCarrierEt != null) {
                    scanCarrierEt.setText(String.valueOf(selected.tanSoMacDinhHz));
                }
            }
            @Override
            public void onNothingSelected(AdapterView<?> p) {}
        });
        c2.addView(UiKit.labeledField(this, "Giao thức hồng ngoại", scanProtocolSpinner));

        LinearLayout freqRow = UiKit.newRow(this);
        scanCarrierEt = UiKit.textInput(this, "Hz", "38000");
        scanRepeatEt = UiKit.textInput(this, "1..6", "2");
        scanDelayEt = UiKit.textInput(this, ">= 300", "650");
        freqRow.addView(UiKit.labeledField(this, "Tần số (Hz)", scanCarrierEt), UiKit.weightLp(this, 1f, 2));
        freqRow.addView(UiKit.labeledField(this, "Số lần lặp", scanRepeatEt), UiKit.weightLp(this, 0.8f, 2));
        freqRow.addView(UiKit.labeledField(this, "Độ trễ (ms)", scanDelayEt), UiKit.weightLp(this, 1f, 2));
        c2.addView(freqRow);

        LinearLayout addrRow = UiKit.newRow(this);
        scanAddrStartEt = UiKit.textInput(this, "vd: 0 hoặc 0x10", "0");
        scanAddrEndEt = UiKit.textInput(this, "vd: 0", "0");
        addrRow.addView(UiKit.labeledField(this, "Địa chỉ bắt đầu", scanAddrStartEt), UiKit.weightLp(this, 1f, 2));
        addrRow.addView(UiKit.labeledField(this, "Địa chỉ kết thúc", scanAddrEndEt), UiKit.weightLp(this, 1f, 2));
        c2.addView(addrRow);

        LinearLayout cmdRow = UiKit.newRow(this);
        scanCmdStartEt = UiKit.textInput(this, "vd: 0", "0");
        scanCmdEndEt = UiKit.textInput(this, "vd: 63", "63");
        scanStepEt = UiKit.textInput(this, "1", "1");
        cmdRow.addView(UiKit.labeledField(this, "Lệnh bắt đầu", scanCmdStartEt), UiKit.weightLp(this, 1f, 2));
        cmdRow.addView(UiKit.labeledField(this, "Lệnh kết thúc", scanCmdEndEt), UiKit.weightLp(this, 1f, 2));
        cmdRow.addView(UiKit.labeledField(this, "Bước nhảy", scanStepEt), UiKit.weightLp(this, 0.7f, 2));
        c2.addView(cmdRow);

        LinearLayout btnRow1 = UiKit.newRow(this);
        btnRow1.addView(UiKit.actionButton(this, "Phát 1 mã", "#2563EB", v -> runSingleProtocolTest()), UiKit.weightLp(this, 1f, 2));
        scanStartBtn = UiKit.actionButton(this, "Bắt đầu dò", "#059669", v -> startAutoScan());
        btnRow1.addView(scanStartBtn, UiKit.weightLp(this, 1f, 2));
        c2.addView(btnRow1);

        LinearLayout btnRow2 = UiKit.newRow(this);
        scanPauseBtn = UiKit.actionButton(this, "Tạm dừng", "#D97706", v -> scanner.tamDungHoacTiepTuc());
        scanStopBtn = UiKit.actionButton(this, "Dừng hẳn", "#DC2626", v -> scanner.dungHan());
        scanPauseBtn.setEnabled(false);
        scanStopBtn.setEnabled(false);
        btnRow2.addView(scanPauseBtn, UiKit.weightLp(this, 1f, 2));
        btnRow2.addView(scanStopBtn, UiKit.weightLp(this, 1f, 2));
        c2.addView(btnRow2);

        scanStatusTv = new TextView(this);
        scanStatusTv.setText("Sẵn sàng. Giới hạn tối đa 256 mã/lô, độ trễ tối thiểu 300 ms.");
        scanStatusTv.setTextColor(Color.parseColor("#93C5FD"));
        scanStatusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        scanStatusTv.setPadding(0, UiKit.dp(this, 6), 0, UiKit.dp(this, 6));
        c2.addView(scanStatusTv);

        LinearLayout saveRow = UiKit.newRow(this);
        saveRow.addView(UiKit.actionButton(this, "Lưu đề xuất", "#CA8A04", v -> saveScannedCode(false)), UiKit.weightLp(this, 1f, 2));
        saveRow.addView(UiKit.actionButton(this, "Lưu mã đang khớp", "#16A34A", v -> saveScannedCode(true)), UiKit.weightLp(this, 1.2f, 2));
        c2.addView(saveRow);
        advancedScanContainer.addView(c2);

        // Card 3: Raw Timing (µs) & Pronto HEX
        LinearLayout c3 = UiKit.createCard(this);
        c3.addView(UiKit.cardTitle(this, "3. PHÁT RAW TIMING (µs) / PRONTO HEX"));

        LinearLayout rawTop = UiKit.newRow(this);
        rawModeSpinner = new Spinner(this);
        rawModeSpinner.setAdapter(UiKit.spinnerAdapter(this, new String[]{"Raw Timing (µs)", "Pronto HEX (0000)"}));
        rawCarrierEt = UiKit.textInput(this, "38000", "38000");
        rawTop.addView(rawModeSpinner, UiKit.weightLp(this, 1.3f, 2));
        rawTop.addView(UiKit.labeledField(this, "Tần số (Hz)", rawCarrierEt), UiKit.weightLp(this, 1f, 2));
        c3.addView(rawTop);

        rawInputEt = UiKit.textInput(this, "Dán mảng xung µs (vd: 9000, 4500, 560, 560, ...) hoặc chuỗi Pronto HEX...", "");
        rawInputEt.setMinLines(3);
        rawInputEt.setMaxLines(5);
        rawInputEt.setGravity(Gravity.TOP | Gravity.START);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.bottomMargin = UiKit.dp(this, 8);
        c3.addView(rawInputEt, rLp);

        LinearLayout rawBtns = UiKit.newRow(this);
        rawBtns.addView(UiKit.actionButton(this, "Phát thử ngay", "#2563EB", v -> runRawOrPronto(false, false)), UiKit.weightLp(this, 1f, 2));
        rawBtns.addView(UiKit.actionButton(this, "Lưu đã xác minh", "#16A34A", v -> runRawOrPronto(true, true)), UiKit.weightLp(this, 1f, 2));
        c3.addView(rawBtns);
        advancedScanContainer.addView(c3);

        container.addView(advancedScanContainer);
        scroll.addView(container);
        return scroll;
    }

    private void setAdvancedScanExpanded(boolean expanded) {
        advancedScanExpanded = expanded;
        if (advancedScanContainer != null) {
            advancedScanContainer.setVisibility(expanded ? View.VISIBLE : View.GONE);
        }
        if (toggleAdvancedScanBtn != null) {
            toggleAdvancedScanBtn.setText(expanded
                    ? "▾ Quét nâng cao & Raw / Pronto (Nhấn để thu gọn)"
                    : "▸ Quét nâng cao & Raw / Pronto (Nhấn để mở)");
        }
    }

    private void reloadPresetsForSelectedCategory() {
        int pos = presetCategorySpinner != null ? Math.max(0, presetCategorySpinner.getSelectedItemPosition()) : 0;
        String cat = DANH_MUC_THIET_BI[pos];
        presetBank = repository.loadPresetsByCategory(cat);
        presetIndex = 0;
        refreshPresetCard();
    }

    private void ensurePresetsLoaded() {
        if (activeDevice != null && presetCategorySpinner != null) {
            for (int i = 0; i < DANH_MUC_THIET_BI.length; i++) {
                if (DANH_MUC_THIET_BI[i].equalsIgnoreCase(activeDevice.loaiThietBi)) {
                    if (presetCategorySpinner.getSelectedItemPosition() != i) {
                        presetCategorySpinner.setSelection(i);
                        return;
                    }
                    break;
                }
            }
        }
        if (presetBank.isEmpty()) {
            reloadPresetsForSelectedCategory();
        } else {
            refreshPresetCard();
        }
    }

    private void refreshPresetCard() {
        if (presetCounterTv == null) return;
        if (presetBank == null || presetBank.isEmpty()) {
            presetCounterTv.setText("Không có bộ mẫu nào trong Preset Bank");
            return;
        }
        if (presetIndex < 0) presetIndex = presetBank.size() - 1;
        if (presetIndex >= presetBank.size()) presetIndex = 0;

        PresetProfile p = presetBank.get(presetIndex);
        presetCounterTv.setText(String.format(Locale.US, "Mẫu %d / %d  •  [%s]",
                presetIndex + 1, presetBank.size(), p.trangThai));
        presetTitleTv.setText(p.tenMau);
        presetMetaTv.setText(p.tomTatThongSo());
        presetNoteTv.setText(p.ghiChu);

        IrCommandEntry mainKey = p.timNut(p.nutKiemTra);
        IrCommandEntry subKey = p.timNut(p.nutKiemTraPhu);
        if (presetTestMainBtn != null && mainKey != null) {
            presetTestMainBtn.setText("Phát thử (" + mainKey.tenNut + ")");
        }
        if (presetTestSubBtn != null && subKey != null) {
            presetTestSubBtn.setText("Thử nút thứ 2 (" + subKey.tenNut + ")");
        }
        if (presetApplyBtn != null) {
            presetApplyBtn.setText("Có phản hồi → Áp cả " + p.danhSachNut.size() + " nút");
        }
    }

    private void testCurrentPreset(boolean useSecondary) {
        ensurePresetsLoaded();
        if (presetBank.isEmpty()) return;
        PresetProfile p = presetBank.get(presetIndex);
        IrCommandEntry key = p.timNut(useSecondary ? p.nutKiemTraPhu : p.nutKiemTra);
        if (key == null) return;

        vibrateShort();
        updateHeaderStatus("Đang phát");
        IrTransmitLog log = hardware.phatNutLenh(p.tenMau, key);
        recordLog(log, true);
        flashLed(log.thanhCong);
        if (presetFeedbackTv != null) {
            presetFeedbackTv.setText(String.format(Locale.US,
                    "Vừa phát \"%s\" (%s • ĐC=0x%02X • Lệnh=0x%02X) → %s",
                    key.tenNut, key.giaoThuc.name(), key.diaChi, key.maLenh,
                    log.thanhCong ? "Thiết bị có kêu bíp / phản hồi không?" : log.thongBao));
        }
    }

    private void movePreset(int delta, boolean autoTransmit) {
        ensurePresetsLoaded();
        if (presetBank.isEmpty()) return;
        presetIndex = (presetIndex + delta + presetBank.size()) % presetBank.size();
        refreshPresetCard();
        if (autoTransmit) {
            testCurrentPreset(false);
        }
    }

    private void applyCurrentPresetToDevice() {
        ensurePresetsLoaded();
        if (presetBank.isEmpty()) return;
        final PresetProfile p = presetBank.get(presetIndex);
        final EditText nameEt = UiKit.textInput(this, "Đặt tên remote (vd: TV Phòng khách)...", p.tenMau);

        AlertDialog.Builder dlg = new AlertDialog.Builder(this)
                .setTitle("Lưu Remote vừa dò khớp")
                .setMessage("Bộ mẫu: " + p.tenMau + " (" + p.danhSachNut.size() + " nút)\nNhập tên để lưu vào danh sách ★ Yêu thích:")
                .setView(nameEt)
                .setPositiveButton("Lưu thành Remote mới", (d, w) -> {
                    DeviceProfile saved = p.taoHoSoMoi(nameEt.getText().toString(), p.nutKiemTra);
                    repository.saveNewCustomProfile(saved);
                    setActiveDevice(saved);
                    refreshDeviceList();
                    Toast.makeText(this, "Đã lưu remote \"" + saved.mauMay + "\" vào ★ Yêu thích!", Toast.LENGTH_LONG).show();
                    selectTab(1);
                })
                .setNegativeButton("Hủy", null);

        if (activeDevice != null) {
            dlg.setNeutralButton("Ghi đè: " + activeDevice.mauMay, (d, w) -> {
                int applied = p.apVaoThietBi(activeDevice, p.nutKiemTra);
                repository.saveDeviceProfile(activeDevice);
                if (!repository.isFavorite(activeDevice.id)) {
                    repository.toggleFavorite(activeDevice.id);
                }
                refreshDeviceList();
                refreshControlTab();
                refreshScanTabDevice();
                Toast.makeText(this, "Đã lưu " + applied + " nút vào \"" + activeDevice.mauMay + "\"!", Toast.LENGTH_LONG).show();
                selectTab(1);
            });
        }
        dlg.show();
    }

    private void refreshScanTabDevice() {
        ensurePresetsLoaded();
        if (scanDeviceTv == null || activeDevice == null) return;
        scanDeviceTv.setText("Thiết bị: " + activeDevice.tieuDeHienThi());
        List<String> names = new ArrayList<>();
        for (IrCommandEntry e : activeDevice.danhSachNut) {
            names.add(e.tenNut + " [" + e.trangThai + "]");
        }
        int prev = scanButtonSpinner.getSelectedItemPosition();
        scanButtonSpinner.setAdapter(UiKit.spinnerAdapter(this, names.toArray(new String[0])));
        if (prev >= 0 && prev < names.size()) scanButtonSpinner.setSelection(prev);
        refreshSelectedScanButton();
    }

    private IrCommandEntry getSelectedScanButton() {
        if (activeDevice == null || scanButtonSpinner == null) return null;
        int pos = scanButtonSpinner.getSelectedItemPosition();
        if (pos < 0 || pos >= activeDevice.danhSachNut.size()) return null;
        return activeDevice.danhSachNut.get(pos);
    }

    private void refreshSelectedScanButton() {
        IrCommandEntry e = getSelectedScanButton();
        if (e == null || scanButtonInfoTv == null) return;
        scanButtonInfoTv.setText(e.tomTatNgan());

        IrProtocol[] protos = IrProtocol.scanSupportedProtocols();
        for (int i = 0; i < protos.length; i++) {
            if (protos[i] == e.giaoThuc) {
                scanProtocolSpinner.setSelection(i);
                break;
            }
        }
        scanCarrierEt.setText(String.valueOf(e.tanSoHz));
        scanRepeatEt.setText(String.valueOf(e.soLanLap));
        if (e.diaChi != null) {
            scanAddrStartEt.setText(String.valueOf(e.diaChi));
            scanAddrEndEt.setText(String.valueOf(e.diaChi));
        }
        if (e.maLenh != null) {
            scanCmdStartEt.setText(String.valueOf(e.maLenh));
        }
    }

    private IrProtocol getSelectedScanProtocol() {
        return IrProtocol.scanSupportedProtocols()[Math.max(0, scanProtocolSpinner.getSelectedItemPosition())];
    }

    private int parseInt(EditText et, int fallback) {
        try {
            String s = et.getText().toString().trim();
            if (s.startsWith("0x") || s.startsWith("0X")) return Integer.parseInt(s.substring(2), 16);
            return Integer.parseInt(s);
        } catch (Exception e) {
            return fallback;
        }
    }

    private void runSingleProtocolTest() {
        IrCommandEntry e = getSelectedScanButton();
        String tenNut = e != null ? e.tenNut : "Thử đơn";
        String devName = activeDevice != null ? activeDevice.tieuDeHienThi() : "Thủ công";
        IrProtocol proto = getSelectedScanProtocol();
        int hz = parseInt(scanCarrierEt, proto.tanSoMacDinhHz);
        int rep = Math.max(1, Math.min(parseInt(scanRepeatEt, 2), 6));
        int dc = parseInt(scanAddrStartEt, 0);
        int ml = parseInt(scanCmdStartEt, 0);

        vibrateShort();
        IrTransmitLog log = hardware.phatGiaoThuc(tenNut + " [Thử đơn]", devName, proto, hz, dc, ml, rep);
        recordLog(log, true);
        flashLed(log.thanhCong);
        scanStatusTv.setText(String.format(Locale.US,
                "Thử đơn %s • ĐC=%d (0x%X) • Lệnh=%d (0x%X) @%d Hz → %s",
                proto.name(), dc, dc, ml, ml, hz, log.thongBao));
    }

    private void startAutoScan() {
        IrCommandEntry e = getSelectedScanButton();
        String tenNut = e != null ? e.tenNut : "Dò mã";
        String devName = activeDevice != null ? activeDevice.tieuDeHienThi() : "Thủ công";
        IrProtocol proto = getSelectedScanProtocol();
        int hz = parseInt(scanCarrierEt, proto.tanSoMacDinhHz);
        int rep = Math.max(1, Math.min(parseInt(scanRepeatEt, 2), 6));
        int dc1 = parseInt(scanAddrStartEt, 0);
        int dc2 = parseInt(scanAddrEndEt, dc1);
        int c1 = parseInt(scanCmdStartEt, 0);
        int c2 = parseInt(scanCmdEndEt, Math.min(63, proto.lenhToiDa));
        int step = Math.max(1, parseInt(scanStepEt, 1));
        int delay = Math.max(AutoScanController.DO_TRE_TOI_THIEU_MS, parseInt(scanDelayEt, 650));

        scanner.batDau(tenNut, devName, proto, hz, rep, dc1, dc2, c1, c2, step, delay);
    }

    private void saveScannedCode(boolean xacMinh) {
        IrCommandEntry e = getSelectedScanButton();
        if (e == null || activeDevice == null) {
            Toast.makeText(this, "Chưa chọn nút mục tiêu để lưu.", Toast.LENGTH_SHORT).show();
            return;
        }
        IrProtocol proto = getSelectedScanProtocol();
        int hz = parseInt(scanCarrierEt, proto.tanSoMacDinhHz);
        int rep = Math.max(1, Math.min(parseInt(scanRepeatEt, 2), 6));
        int dc = (scanner.getDiaChiVuaPhat() != null && (scanner.isDangChay() || scanner.isDangTamDung()))
                ? scanner.getDiaChiVuaPhat() : parseInt(scanAddrStartEt, 0);
        int ml = (scanner.getLenhVuaPhat() != null && (scanner.isDangChay() || scanner.isDangTamDung()))
                ? scanner.getLenhVuaPhat() : parseInt(scanCmdStartEt, 0);

        try {
            UniversalIrEncoder.validate(proto, dc, ml);
        } catch (Exception ex) {
            Toast.makeText(this, ex.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }

        e.giaoThuc = proto;
        e.tanSoHz = hz;
        e.diaChi = dc;
        e.maLenh = ml;
        e.soLanLap = rep;
        e.rawPatternUs = null;
        e.prontoHex = null;
        e.daXacMinh = xacMinh;
        e.trangThai = xacMinh ? IrCommandEntry.TRANG_THAI_DA_XAC_MINH : IrCommandEntry.TRANG_THAI_DE_XUAT;

        repository.saveDeviceProfile(activeDevice);
        refreshScanTabDevice();
        refreshControlTab();
        Toast.makeText(this, "Đã lưu nút \"" + e.tenNut + "\" → " + e.trangThai, Toast.LENGTH_SHORT).show();
    }

    private void runRawOrPronto(boolean save, boolean xacMinh) {
        IrCommandEntry e = getSelectedScanButton();
        String tenNut = e != null ? e.tenNut : "Raw/Pronto";
        String devName = activeDevice != null ? activeDevice.tieuDeHienThi() : "Thủ công";
        boolean isPronto = rawModeSpinner.getSelectedItemPosition() == 1;
        String input = rawInputEt.getText().toString().trim();
        int rep = Math.max(1, Math.min(parseInt(scanRepeatEt, 2), 6));

        try {
            IrTransmitLog log;
            if (isPronto) {
                RawProntoParser.ParsedSignal sig = RawProntoParser.parseProntoHex(input, rep);
                log = hardware.phatMangTiming(tenNut + " [Pronto]", devName, IrProtocol.PRONTO, 0,
                        sig.tanSoHz, null, null, rep, sig.patternUs);
                if (save && e != null && activeDevice != null) {
                    e.giaoThuc = IrProtocol.PRONTO;
                    e.tanSoHz = sig.tanSoHz;
                    e.diaChi = null;
                    e.maLenh = null;
                    e.rawPatternUs = null;
                    e.prontoHex = input;
                    e.soLanLap = rep;
                    e.daXacMinh = xacMinh;
                    e.trangThai = xacMinh ? IrCommandEntry.TRANG_THAI_DA_XAC_MINH : IrCommandEntry.TRANG_THAI_DE_XUAT;
                    repository.saveDeviceProfile(activeDevice);
                    refreshScanTabDevice();
                    refreshControlTab();
                }
            } else {
                int hz = parseInt(rawCarrierEt, 38000);
                RawProntoParser.ParsedSignal sig = RawProntoParser.parseRawTimingUs(input, hz);
                if (sig.canhBao != null) Toast.makeText(this, sig.canhBao, Toast.LENGTH_LONG).show();
                log = hardware.phatMangTiming(tenNut + " [Raw µs]", devName, IrProtocol.RAW, 0,
                        sig.tanSoHz, null, null, rep, sig.patternUs);
                if (save && e != null && activeDevice != null) {
                    e.giaoThuc = IrProtocol.RAW;
                    e.tanSoHz = sig.tanSoHz;
                    e.diaChi = null;
                    e.maLenh = null;
                    e.rawPatternUs = sig.patternUs;
                    e.prontoHex = null;
                    e.soLanLap = rep;
                    e.daXacMinh = xacMinh;
                    e.trangThai = xacMinh ? IrCommandEntry.TRANG_THAI_DA_XAC_MINH : IrCommandEntry.TRANG_THAI_DE_XUAT;
                    repository.saveDeviceProfile(activeDevice);
                    refreshScanTabDevice();
                    refreshControlTab();
                }
            }
            vibrateShort();
            recordLog(log, true);
            flashLed(log.thanhCong);
            Toast.makeText(this, log.thongBao, Toast.LENGTH_SHORT).show();
        } catch (Exception ex) {
            Toast.makeText(this, "Lỗi dữ liệu: " + ex.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // =========================================================================
    // TAB 4: DEBUG & XUẤT NHẬT KÝ / JSON (100% TIẾNG VIỆT CÓ DẤU)
    // =========================================================================
    private View buildDebugTab() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 24));

        LinearLayout hwCard = UiKit.createCard(this);
        hwCard.addView(UiKit.cardTitle(this, "1. KIỂM TRA PHẦN CỨNG HỒNG NGOẠI"));
        debugHwTv = UiKit.monoText(this);
        hwCard.addView(debugHwTv);
        container.addView(hwCard);

        LinearLayout lastCard = UiKit.createCard(this);
        lastCard.addView(UiKit.cardTitle(this, "2. CHI TIẾT LẦN PHÁT GẦN NHẤT"));
        debugLastTv = UiKit.monoText(this);
        debugLastTv.setText("Chưa có lần phát hồng ngoại nào.");
        lastCard.addView(debugLastTv);
        container.addView(lastCard);

        LinearLayout actCard = UiKit.createCard(this);
        actCard.addView(UiKit.cardTitle(this, "3. XUẤT NHẬT KÝ / HỒ SƠ JSON"));
        LinearLayout row = UiKit.newRow(this);
        row.addView(UiKit.actionButton(this, "Xuất hồ sơ JSON", "#2563EB", v -> exportActiveProfileJson()), UiKit.weightLp(this, 1f, 2));
        row.addView(UiKit.actionButton(this, "Xuất nhật ký", "#0284C7", v -> exportLogs()), UiKit.weightLp(this, 1f, 2));
        row.addView(UiKit.actionButton(this, "Xóa log", "#475569", v -> {
            logLines.clear();
            refreshDebugTab();
        }), UiKit.weightLp(this, 0.7f, 2));
        actCard.addView(row);
        container.addView(actCard);

        LinearLayout logCard = UiKit.createCard(this);
        logCard.addView(UiKit.cardTitle(this, "4. NHẬT KÝ PHÁT HỒNG NGOẠI"));
        debugLogTv = UiKit.monoText(this);
        debugLogTv.setText("(Trống)");
        logCard.addView(debugLogTv);
        container.addView(logCard);

        scroll.addView(container);
        return scroll;
    }

    private void refreshDebugTab() {
        if (debugHwTv != null) {
            debugHwTv.setText(
                    "Trạng thái mắt IR: " + (hardware.coMatHongNgoai() ? "Sẵn sàng (Có mắt hồng ngoại)" : "Không có mắt hồng ngoại") + "\n" +
                    "Dải tần số hỗ trợ: " + hardware.moTaDaiTanSo() + "\n" +
                    "Hỗ trợ 36 kHz (RC5/RC6): " + (hardware.hoTroTanSo(36000) ? "Có" : "Không") + "\n" +
                    "Hỗ trợ 38 kHz (NEC/Samsung/LG): " + (hardware.hoTroTanSo(38000) ? "Có" : "Không") + "\n" +
                    "Hỗ trợ 40 kHz (Sony SIRC): " + (hardware.hoTroTanSo(40000) ? "Có" : "Không") + "\n" +
                    "Số gói mã offline (index): " + repository.getPackIndex().size() + " gói (.json.gz)"
            );
        }
        if (debugLastTv != null && lastLog != null) {
            debugLastTv.setText(lastLog.chiTietTiengViet());
        }
        if (debugLogTv != null) {
            if (logLines.isEmpty()) {
                debugLogTv.setText("(Trống)");
            } else {
                StringBuilder sb = new StringBuilder();
                for (int i = logLines.size() - 1; i >= 0; i--) {
                    sb.append(logLines.get(i)).append('\n');
                }
                debugLogTv.setText(sb.toString());
            }
        }
    }

    private void exportActiveProfileJson() {
        if (activeDevice == null) {
            Toast.makeText(this, "Chưa chọn thiết bị để xuất JSON.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            String json = activeDevice.toJson().toString(2);
            String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            File f = repository.saveExportFile(activeDevice.id + "_" + ts + ".json", json);
            Toast.makeText(this, "Đã lưu JSON: " + f.getAbsolutePath(), Toast.LENGTH_LONG).show();
            shareText("Hồ sơ IR — " + activeDevice.tieuDeHienThi(), json);
        } catch (Exception e) {
            Toast.makeText(this, "Lỗi xuất JSON: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void exportLogs() {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("=== Nhật ký Universal IR Studio ===\n");
            sb.append("Thiết bị Android: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
              .append(" (Android ").append(Build.VERSION.RELEASE).append(")\n");
            sb.append("Mắt hồng ngoại: ").append(hardware.coMatHongNgoai() ? "Có" : "Không có mắt hồng ngoại").append('\n');
            sb.append("Dải tần số: ").append(hardware.moTaDaiTanSo()).append("\n\n");
            sb.append("--- Lần phát gần nhất ---\n");
            sb.append(lastLog != null ? lastLog.chiTietTiengViet() : "(Chưa có)").append("\n\n");
            sb.append("--- Lịch sử ---\n");
            for (String l : logLines) sb.append(l).append('\n');

            String text = sb.toString();
            String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            File f = repository.saveExportFile("nhat_ky_ir_" + ts + ".txt", text);
            Toast.makeText(this, "Đã lưu nhật ký: " + f.getAbsolutePath(), Toast.LENGTH_LONG).show();
            shareText("Nhật ký Universal IR Studio", text);
        } catch (Exception e) {
            Toast.makeText(this, "Lỗi xuất nhật ký: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void shareText(String subject, String text) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, subject);
        i.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(i, subject));
    }

    // =========================================================================
    // TIỆN ÍCH CHUNG
    // =========================================================================
    private void recordLog(IrTransmitLog log, boolean updateDebugNow) {
        lastLog = log;
        logLines.add(log.dongNhatKy());
        if (logLines.size() > MAX_LOGS) logLines.remove(0);
        if (updateDebugNow && tabViews[3] != null && tabViews[3].getVisibility() == View.VISIBLE) {
            refreshDebugTab();
        }
    }

    private void updateHeaderStatus(String state) {
        if (headerStateTv == null) return;
        if (!hardware.coMatHongNgoai()) {
            headerStateTv.setText("Không có mắt hồng ngoại");
            headerStateTv.setTextColor(Color.parseColor("#F87171"));
        } else {
            headerStateTv.setText(state);
            headerStateTv.setTextColor("Đang phát".equals(state)
                    ? Color.parseColor("#FBBF24") : Color.parseColor("#4ADE80"));
        }
    }

    private void flashLed(boolean ok) {
        if (irLedView == null) return;
        int col = ok ? Color.parseColor("#EF4444") : Color.parseColor("#F59E0B");
        irLedView.setBackground(UiKit.roundedRect(col, Color.WHITE, 1, UiKit.dp(this, 6)));
        uiHandler.removeCallbacks(resetLedRunnable);
        uiHandler.postDelayed(resetLedRunnable, 160);
    }

    private final Runnable resetLedRunnable = () -> {
        if (irLedView != null) {
            irLedView.setBackground(UiKit.roundedRect(Color.parseColor("#334155"), Color.parseColor("#64748B"), 1, UiKit.dp(this, 6)));
        }
        if (scanner != null && !scanner.isDangChay()) {
            updateHeaderStatus("Sẵn sàng");
        }
    };

    private void vibrateShort() {
        if (vibrator == null || !vibrator.hasVibrator()) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                //noinspection deprecation
                vibrator.vibrate(20);
            }
        } catch (Throwable ignored) {
        }
    }
}
