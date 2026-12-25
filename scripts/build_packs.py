#!/usr/bin/env python3
"""
Tải kho mã hồng ngoại thật từ probonopd/irdb (GitHub) cho hàng loạt hãng lớn
(Samsung, LG, Sony, Panasonic, Philips, Toshiba, Sharp, Pioneer, Yamaha, Denon, Onkyo, JBL, Vizio, TCL...)
và nén thành các gói offline GZIP (.json.gz) + chỉ mục nhẹ index.json.
Mọi mã tải về đều giữ nguyên daXacMinh = false (ĐỀ XUẤT) cho đến khi người dùng xác nhận trên thiết bị thật.
"""
import concurrent.futures
import csv
import gzip
import io
import json
import os
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PACK_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "ir_packs")
os.makedirs(PACK_DIR, exist_ok=True)

RAW_BASE = "https://raw.githubusercontent.com/probonopd/irdb/master/codes"

# Danh sách các bộ mã thực tế từ probonopd/irdb (đã ánh xạ chuẩn sang giao thức UniversalIrEncoder)
# Format: (pack_id, brand_name, category_vi, model_label, irdb_rel_path)
SOURCES = [
    # TV đa hãng
    ("samsung",   "Samsung",   "TV",         "TV Samsung (Samsung32 - Dev 7)",      "Samsung/TV/7,7.csv"),
    ("samsung",   "Samsung",   "Đầu phát",   "Đầu DVD/BD Samsung (Dev 7)",          "Samsung/DVD_Player/7,7.csv"),
    ("lg",        "LG",        "TV",         "TV LG (NEC - Dev 4)",                 "LG/TV/4,-1.csv"),
    ("lg",        "LG",        "Đầu phát",   "Đầu DVD LG (NEC - Dev 44)",           "LG/DVD_Player/44,-1.csv"),
    ("sony",      "Sony",      "TV",         "TV Sony (SIRC-12 - Dev 1)",           "Sony/TV/1,-1.csv"),
    ("sony",      "Sony",      "Đầu phát",   "Đầu DVD Sony (SIRC-20 - Dev 26)",     "Sony/DVD_Player/26,73.csv"),
    ("panasonic", "Panasonic", "TV",         "TV Panasonic (Kaseikyo - Dev 128)",   "Panasonic/TV/128,0.csv"),
    ("panasonic", "Panasonic", "Đầu phát",   "Đầu DVD Panasonic (Dev 176)",         "Panasonic/DVD_Player/176,0.csv"),
    ("philips",   "Philips",   "TV",         "TV Philips (RC5 - Dev 0)",            "Philips/TV/0,-1.csv"),
    ("philips",   "Philips",   "Đầu phát",   "Đầu DVD Philips (RC6 - Dev 4)",       "Philips/DVD_Player/4,-1.csv"),
    ("toshiba",   "Toshiba",   "TV",         "TV Toshiba (NEC - Dev 64)",           "Toshiba/TV/64,-1.csv"),
    ("toshiba",   "Toshiba",   "Đầu phát",   "Đầu DVD Toshiba (NEC - Dev 69)",      "Toshiba/DVD_Player/69,-1.csv"),
    ("sharp",     "Sharp",     "TV",         "TV Sharp (NEC - Dev 1)",              "Sharp/TV/1,-1.csv"),
    ("vizio",     "Vizio",     "TV",         "TV Vizio (NEC - Dev 4)",              "Vizio/TV/4,-1.csv"),
    ("tcl",       "TCL",       "TV",         "TV TCL / RCA (NEC)",                  "TCL/TV/4,-1.csv"),

    # Amply / AV Receiver đa hãng
    ("yamaha",    "Yamaha",    "Amply / AV", "Amply Yamaha (NEC - Dev 122)",        "Yamaha/Receiver/122,-1.csv"),
    ("yamaha",    "Yamaha",    "Amply / AV", "Amply Yamaha (NEC - Dev 126)",        "Yamaha/Receiver/126,-1.csv"),
    ("pioneer",   "Pioneer",   "Amply / AV", "Amply Pioneer (NEC - Dev 165)",       "Pioneer/Receiver/165,-1.csv"),
    ("onkyo",     "Onkyo",     "Amply / AV", "Amply Onkyo (NEC - Dev 210)",         "Onkyo/Receiver/210,109.csv"),
    ("onkyo",     "Onkyo",     "Amply / AV", "Amply Onkyo (NEC - Dev 210/108)",     "Onkyo/Receiver/210,108.csv"),
    ("denon",     "Denon",     "Amply / AV", "Amply Denon (Kaseikyo - Dev 4)",      "Denon/Receiver/4,1.csv"),
    ("marantz",   "Marantz",   "Amply / AV", "Amply Marantz (RC5 - Dev 16)",        "Marantz/Receiver/16,-1.csv"),
    ("harman",    "Harman/JBL","Amply / AV", "Amply Harman Kardon (NEC - Dev 128)", "Harman_Kardon/Receiver/128,112.csv"),
    ("jvc",       "JVC",       "Amply / AV", "Amply JVC (NEC - Dev 163)",           "JVC/Receiver/163,-1.csv"),
    ("sony",      "Sony",      "Amply / AV", "Amply Sony AV1 (SIRC-12 - Dev 16)",   "Sony/Receiver/16,-1.csv"),
    ("sony",      "Sony",      "Amply / AV", "Amply Sony AV2 (SIRC-15 - Dev 48)",   "Sony/Receiver/48,-1.csv"),
]

PROTO_MAP = {
    "NEC1": ("NEC", 38000),
    "NEC2": ("NEC", 38000),
    "NEC":  ("NEC", 38000),
    "NECx1": ("SAMSUNG", 38000),
    "NECx2": ("SAMSUNG", 38000),
    "Samsung32": ("SAMSUNG", 38000),
    "Sony12": ("SIRC_12", 40000),
    "Sony15": ("SIRC_15", 40000),
    "Sony20": ("SIRC_20", 40000),
    "Panasonic": ("PANASONIC", 36700),
    "Kaseikyo": ("PANASONIC", 36700),
    "RC5": ("RC5", 36000),
    "RC6": ("RC6", 36000),
    "LG": ("LG", 38000),
}


def classify_group(name_upper):
    if any(k in name_upper for k in ("POWER", "ON", "OFF", "SLEEP", "STANDBY")):
        return "NGUỒN"
    if any(k in name_upper for k in ("VOL", "MUTE", "MUTING", "BASS", "TREB")):
        return "ÂM LƯỢNG"
    if any(k in name_upper for k in ("CH", "PROG", "TUNER", "PRESET", "FM", "AM")):
        return "KÊNH / ĐÀI"
    if any(k in name_upper for k in ("INPUT", "SOURCE", "HDMI", "AV", "VIDEO", "DVD", "CD", "AUX", "TV", "USB", "PHONO")):
        return "NGÕ VÀO"
    if any(k in name_upper for k in ("UP", "DOWN", "LEFT", "RIGHT", "MENU", "OK", "ENTER", "SELECT", "BACK", "RETURN", "EXIT", "HOME", "DISP")):
        return "ĐIỀU HƯỚNG"
    if any(k in name_upper for k in ("PLAY", "PAUSE", "STOP", "NEXT", "PREV", "REW", "FF", "SKIP", "REPEAT")):
        return "PHÁT NHẠC"
    if name_upper.isdigit() or name_upper in ("0", "1", "2", "3", "4", "5", "6", "7", "8", "9"):
        return "PHÍM SỐ"
    return "CHỨC NĂNG"


def fetch_csv(item):
    pack_id, brand, cat, label, rel = item
    url = f"{RAW_BASE}/{rel}"
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "UniversalIrStudio/1.0"})
        with urllib.request.urlopen(req, timeout=12) as resp:
            text = resp.read().decode("utf-8", errors="replace")
    except Exception as e:
        return (item, None, str(e))

    reader = csv.DictReader(io.StringIO(text))
    buttons = []
    seen = set()
    default_proto = None
    default_hz = 38000

    for row in reader:
        fname = (row.get("functionname") or "").strip()
        praw = (row.get("protocol") or "").strip()
        if not fname or praw not in PROTO_MAP:
            continue
        try:
            dev = int(row["device"])
            sub = int(row["subdevice"])
            func = int(row["function"])
        except Exception:
            continue

        proto, hz = PROTO_MAP[praw]
        addr = dev if sub < 0 else ((dev & 0xFF) | ((sub & 0xFF) << 8))
        if proto == "SIRC_20" and sub >= 0:
            addr = (dev & 0x1F) | ((sub & 0xFF) << 5)

        key = (proto, addr, func)
        if key in seen:
            continue
        seen.add(key)

        if default_proto is None:
            default_proto, default_hz = proto, hz

        buttons.append({
            "maNut": f"K_{len(buttons)+1}",
            "tenNut": fname,
            "nhom": classify_group(fname.upper()),
            "giaoThuc": proto,
            "tanSoHz": hz,
            "diaChi": addr,
            "maLenh": func,
            "soLanLap": 3 if proto.startswith("SIRC") else 2,
            "rawPatternUs": None,
            "prontoHex": None,
            "daXacMinh": False,
            "trangThai": "ĐỀ XUẤT",
            "ghiChu": f"IRDB: {rel}",
        })
        if len(buttons) >= 48:
            break

    if not buttons:
        return (item, None, "No compatible rows")

    profile = {
        "id": f"{pack_id}_{rel.replace('/', '_').replace(',', '_').replace('.csv', '')}".lower(),
        "hang": brand,
        "loaiThietBi": cat,
        "mauMay": label,
        "giaoThucMacDinh": default_proto or "NEC",
        "tanSoMacDinhHz": default_hz,
        "ghiChu": f"Nạp offline từ IRDB ({len(buttons)} nút, trạng thái ĐỀ XUẤT).",
        "danhSachNut": buttons,
    }
    return (item, profile, None)


def blank_device(dev_id, brand, cat, label, proto, hz, keys, note):
    return {
        "id": dev_id,
        "hang": brand,
        "loaiThietBi": cat,
        "mauMay": label,
        "giaoThucMacDinh": proto,
        "tanSoMacDinhHz": hz,
        "ghiChu": note,
        "danhSachNut": [
            {
                "maNut": k[0], "tenNut": k[1], "nhom": k[2],
                "giaoThuc": proto, "tanSoHz": hz,
                "diaChi": None, "maLenh": None, "soLanLap": 2,
                "rawPatternUs": None, "prontoHex": None,
                "daXacMinh": False, "trangThai": "CHƯA XÁC MINH", "ghiChu": ""
            } for k in keys
        ],
    }


def main():
    # Xóa các gói cũ trước khi sinh lại
    for f in os.listdir(PACK_DIR):
        if f.endswith(".json.gz") or f == "index.json":
            os.remove(os.path.join(PACK_DIR, f))

    packs_map = {}  # pack_id -> {hang, thietBi[]}

    print(f"Đang tải {len(SOURCES)} bộ mã thật từ probonopd/irdb...")
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex:
        for item, prof, err in ex.map(fetch_csv, SOURCES):
            pack_id, brand, cat, label, rel = item
            if prof:
                packs_map.setdefault(pack_id, {"hang": brand, "thietBi": []})["thietBi"].append(prof)
                print(f"  [OK] {brand:10s} | {label:38s} -> {len(prof['danhSachNut'])} nút")
            else:
                print(f"  [--] Bỏ qua {rel}: {err}")

    # Bổ sung khung rỗng Điều hòa & Quạt (vì điều hòa/quạt cần dò hoặc nạp Raw/Pronto thực tế)
    extras = [
        ("sunhouse", "Sunhouse", blank_device("sunhouse_shd7727", "Sunhouse", "Quạt", "Quạt hơi nước Sunhouse SHD7727 (OEM Kadeer)", "NEC", 38000,
            [("POWER","Bật / Tắt","NGUỒN"),("SPEED","Tốc độ gió","ĐIỀU KHIỂN"),("COOL","Làm mát (Cool)","ĐIỀU KHIỂN"),
             ("SWING","Đảo gió (Swing)","ĐIỀU KHIỂN"),("TIMER","Hẹn giờ (Timer)","ĐIỀU KHIỂN"),("ION","Tạo Ion âm","ĐIỀU KHIỂN")],
            "Sunhouse SHD7727 (150W, 40L - OEM Ningbo Kadeer). Chưa có mã NEC công khai — giữ lâu nút để mở Dò mã NEC 38 kHz (thử ĐC 0, 1, 128, 255).")),
        ("daikin", "Daikin", blank_device("daikin_ac_blank", "Daikin", "Điều hòa", "Điều hòa Daikin (Khung Raw/Pronto)", "RAW", 38000,
            [("ON","Bật điều hòa","NGUỒN"),("OFF","Tắt điều hòa","NGUỒN"),("T24","Lạnh 24°C","NHIỆT ĐỘ"),("T26","Lạnh 26°C","NHIỆT ĐỘ")],
            "Khung rỗng: điều hòa dùng gói trạng thái dài, nạp Raw µs hoặc Pronto HEX.")),
        ("panasonic", "Panasonic", blank_device("pana_ac_blank", "Panasonic", "Điều hòa", "Điều hòa Panasonic (Khung Raw/Pronto)", "RAW", 36700,
            [("ON","Bật điều hòa","NGUỒN"),("OFF","Tắt điều hòa","NGUỒN"),("T25","Lạnh 25°C","NHIỆT ĐỘ")],
            "Khung rỗng: nạp Raw µs hoặc Pronto HEX.")),
        ("lg", "LG", blank_device("lg_ac_blank", "LG", "Điều hòa", "Điều hòa LG (Khung LG28 tự dò)", "LG", 38000,
            [("ON","Bật điều hòa","NGUỒN"),("OFF","Tắt điều hòa","NGUỒN"),("T25","Lạnh 25°C","NHIỆT ĐỘ")],
            "Khung rỗng LG28 — dùng tab Dò mã để dò.")),
        ("generic_nec", "Phổ thông (NEC)", blank_device("nec_fan_blank", "Phổ thông (NEC)", "Quạt", "Quạt điện NEC (Khung tự dò)", "NEC", 38000,
            [("PWR","Bật / Tắt","NGUỒN"),("SPD","Tốc độ gió","ĐIỀU KHIỂN"),("SWG","Đảo gió","ĐIỀU KHIỂN"),("TMR","Hẹn giờ","ĐIỀU KHIỂN")],
            "Khung rỗng: dùng tab Dò mã NEC 38 kHz.")),
    ]
    for pid, brand, dev in extras:
        packs_map.setdefault(pid, {"hang": brand, "thietBi": []})["thietBi"].append(dev)

    index_entries = []
    tot_raw = tot_gz = tot_dev = tot_btn = 0
    for pid in sorted(packs_map.keys()):
        info = packs_map[pid]
        devs = info["thietBi"]
        fname = f"{pid}.json.gz"
        payload = {"schemaVersion": 1, "maGoi": pid, "hang": info["hang"], "thietBi": devs}
        raw = json.dumps(payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        gz_path = os.path.join(PACK_DIR, fname)
        with gzip.open(gz_path, "wb", compresslevel=9) as gz:
            gz.write(raw)
        gz_sz = os.path.getsize(gz_path)
        tot_raw += len(raw)
        tot_gz += gz_sz
        tot_dev += len(devs)
        tot_btn += sum(len(d["danhSachNut"]) for d in devs)

        index_entries.append({
            "maGoi": pid,
            "hang": info["hang"],
            "tepNen": fname,
            "soThietBi": len(devs),
            "loaiThietBi": sorted(list({d["loaiThietBi"] for d in devs})),
            "giaoThuc": sorted(list({d["giaoThucMacDinh"] for d in devs})),
            "moTa": f"{len(devs)} thiết bị ({', '.join(sorted(list({d['loaiThietBi'] for d in devs})))})",
        })

    idx_path = os.path.join(PACK_DIR, "index.json")
    with open(idx_path, "w", encoding="utf-8") as f:
        json.dump({"schemaVersion": 1, "tongSoGoi": len(index_entries), "goiMa": index_entries}, f, ensure_ascii=False, indent=2)

    build_universal_preset_bank(packs_map)

    print(f"\nHOÀN TẤT KHO OFFLINE: {len(index_entries)} hãng | {tot_dev} thiết bị | {tot_btn} nút lệnh")
    print(f"Dung lượng: raw={tot_raw/1024:.1f} KB -> nén .json.gz={tot_gz/1024:.1f} KB (tiết kiệm {100*(1-tot_gz/tot_raw):.1f}%)")


def build_universal_preset_bank(packs_map):
    """
    Sinh gói assets/ir_packs/preset_bank.json.gz dùng cho chế độ Thử bộ mẫu nhanh (kiểu Điều khiển Mi)
    cho TẤT CẢ các loại thiết bị: TV, Amply / AV, Quạt (cả NEC lẫn FAN_12BIT Symphony/Kadeer).
    Tất cả mang trangThai = 'ĐỀ XUẤT', daXacMinh = False cho đến khi người dùng xác nhận phản hồi thật.
    """
    presets = []

    # 1. Tự động trích xuất Preset Bank từ toàn bộ TV & Amply / AV thật đã tải từ IRDB
    for pid in sorted(packs_map.keys()):
        for dev in packs_map[pid]["thietBi"]:
            btns = [b for b in dev["danhSachNut"] if b["diaChi"] is not None and b["maLenh"] is not None]
            if not btns:
                continue
            # Tìm nút thử chính (Power) và nút thử phụ (Vol+ / Mute / Input)
            main_btn = next((b for b in btns if "POWER" in b["tenNut"].upper() and "OFF" not in b["tenNut"].upper()), btns[0])
            sub_btn = next((b for b in btns if any(k in b["tenNut"].upper() for k in ("MUTE", "VOL+", "VOL UP", "VOLUME +", "VOLUME+"))), btns[min(1, len(btns)-1)])
            presets.append({
                "id": "preset_" + dev["id"],
                "tenMau": f"{dev['hang']} — {dev['mauMay']}",
                "loaiThietBi": dev["loaiThietBi"],
                "giaoThuc": main_btn["giaoThuc"],
                "carrierHz": main_btn["tanSoHz"],
                "diaChi": main_btn["diaChi"],
                "nutKiemTra": main_btn["maNut"],
                "nutKiemTraPhu": sub_btn["maNut"],
                "trangThai": "ĐỀ XUẤT",
                "daXacMinh": False,
                "ghiChu": f"Bộ mẫu từ IRDB ({len(btns)} nút, {dev['loaiThietBi']})",
                "danhSachNut": btns,
            })

    # 2. Bộ mẫu OEM Quạt / Quạt hơi nước (gồm cả chuẩn FAN_12BIT Symphony/Kadeer lẫn NEC)
    def make_fan_preset(pid, ten_mau, proto, hz, dc, cmds, ghi_chu):
        specs = [
            ("POWER", "Bật / Tắt",       "NGUỒN",      cmds[0]),
            ("SPEED", "Tốc độ gió",      "ĐIỀU KHIỂN", cmds[1]),
            ("COOL",  "Làm mát (Cool)",  "ĐIỀU KHIỂN", cmds[2]),
            ("SWING", "Đảo gió (Swing)", "ĐIỀU KHIỂN", cmds[3]),
            ("TIMER", "Hẹn giờ (Timer)", "ĐIỀU KHIỂN", cmds[4]),
            ("ION",   "Tạo Ion âm",      "ĐIỀU KHIỂN", cmds[5]),
        ]
        buttons = []
        for ma, ten, nhom, ml in specs:
            buttons.append({
                "maNut": ma, "tenNut": ten, "nhom": nhom,
                "giaoThuc": proto, "tanSoHz": hz,
                "diaChi": dc, "maLenh": ml, "soLanLap": 4 if proto == "FAN_12BIT" else 2,
                "rawPatternUs": None, "prontoHex": None,
                "daXacMinh": False, "trangThai": "ĐỀ XUẤT",
                "ghiChu": ten_mau,
            })
        return {
            "id": pid,
            "tenMau": ten_mau,
            "loaiThietBi": "Quạt",
            "giaoThuc": proto,
            "carrierHz": hz,
            "diaChi": dc,
            "nutKiemTra": "POWER",
            "nutKiemTraPhu": "SWING",
            "trangThai": "ĐỀ XUẤT",
            "daXacMinh": False,
            "ghiChu": ghi_chu,
            "danhSachNut": buttons,
        }

    fan_presets = [
        # Nhóm FAN_12BIT (chuẩn quạt hơi nước 12-bit 38 kHz cực phổ biến trên Symphony / Sunhouse / Kadeer / Midea)
        make_fan_preset("fan_12b_01", "Quạt 12-bit 01 (Symphony / Kadeer A - 0xD)", "FAN_12BIT", 38000, 0x0D,
                        (0x81, 0x82, 0x84, 0x88, 0x90, 0xA0), "Chuẩn 12-bit 1250/420 µs (prefix 0xD, phổ biến trên quạt hơi nước)"),
        make_fan_preset("fan_12b_02", "Quạt 12-bit 02 (Symphony / Kadeer B - 0xD)", "FAN_12BIT", 38000, 0x0D,
                        (0x83, 0x85, 0x86, 0x89, 0x8A, 0x8C), "Chuẩn 12-bit 1250/420 µs biến thể B (prefix 0xD)"),
        make_fan_preset("fan_12b_03", "Quạt 12-bit 03 (Sunhouse / Kangaroo - 0xC)", "FAN_12BIT", 38000, 0x0C,
                        (0x01, 0x02, 0x04, 0x08, 0x10, 0x20), "Chuẩn 12-bit 1250/420 µs (prefix 0xC)"),
        make_fan_preset("fan_12b_04", "Quạt 12-bit 04 (Midea / OEM Fan - 0xB)", "FAN_12BIT", 38000, 0x0B,
                        (0x01, 0x02, 0x04, 0x08, 0x10, 0x20), "Chuẩn 12-bit 1250/420 µs (prefix 0xB)"),
        make_fan_preset("fan_12b_05", "Quạt 12-bit 05 (OEM Air Cooler - 0x8)", "FAN_12BIT", 38000, 0x08,
                        (0x01, 0x02, 0x04, 0x08, 0x10, 0x20), "Chuẩn 12-bit 1250/420 µs (prefix 0x8)"),
        # Nhóm NEC OEM phổ biến
        make_fan_preset("fan_nec_01", "Quạt NEC 01 (Addr 0x00 - 0x01..0x06)", "NEC", 38000, 0x00,
                        (0x01, 0x02, 0x03, 0x04, 0x05, 0x06), "NEC chuẩn Addr 0x00 lệnh tuần tự"),
        make_fan_preset("fan_nec_02", "Quạt NEC 02 (Addr 0x00 - 0x45 Power)", "NEC", 38000, 0x00,
                        (0x45, 0x46, 0x47, 0x44, 0x40, 0x43), "Remote mỏng 6 phím NEC Addr 0x00"),
        make_fan_preset("fan_nec_03", "Quạt NEC 03 (Addr 0x80 - Midea/OEM)", "NEC", 38000, 0x80,
                        (0x01, 0x02, 0x04, 0x08, 0x10, 0x12), "NEC Addr 0x80 (128)"),
        make_fan_preset("fan_nec_04", "Quạt NEC 04 (Addr 0x01 - Air Cooler)", "NEC", 38000, 0x01,
                        (0x01, 0x02, 0x03, 0x04, 0x05, 0x06), "NEC Addr 0x01"),
        make_fan_preset("fan_nec_05", "Quạt NEC 05 (Addr 0xFF - Generic)", "NEC", 38000, 0xFF,
                        (0x00, 0x01, 0x02, 0x03, 0x04, 0x05), "NEC Addr 0xFF (255)"),
        make_fan_preset("fan_nec_06", "Quạt NEC 06 (Mở rộng 0x6B86)", "NEC", 38000, 0x6B86,
                        (0x01, 0x02, 0x03, 0x04, 0x05, 0x06), "NEC 16-bit mở rộng 0x6B86"),
        make_fan_preset("fan_nec_07", "Quạt NEC 07 (Mở rộng 0xF300)", "NEC", 38000, 0xF300,
                        (0x90, 0x91, 0x92, 0x93, 0x94, 0x95), "NEC 16-bit mở rộng 0xF300"),
    ]
    presets.extend(fan_presets)

    raw = json.dumps({"schemaVersion": 1, "presetBank": presets}, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    out_path = os.path.join(PACK_DIR, "preset_bank.json.gz")
    with gzip.open(out_path, "wb", compresslevel=9) as gz:
        gz.write(raw)
    print(f"  [PRESET BANK] preset_bank.json.gz: {len(presets)} bộ mẫu đa thiết bị | raw={len(raw)}B -> gz={os.path.getsize(out_path)}B")


if __name__ == "__main__":
    main()
