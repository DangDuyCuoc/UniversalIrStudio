package com.universal.irstudio.model;

/**
 * Danh sách giao thức hồng ngoại được hỗ trợ đầy đủ bộ mã hóa (µs).
 */
public enum IrProtocol {
    SIRC_12("Sony SIRC 12-bit", 12, 40000, 31, 127),
    SIRC_15("Sony SIRC 15-bit", 15, 40000, 255, 127),
    SIRC_20("Sony SIRC 20-bit", 20, 40000, 8191, 127),
    NEC("NEC (32-bit)", 32, 38000, 65535, 255),
    SAMSUNG("Samsung (32-bit)", 32, 38000, 65535, 255),
    LG("LG (28-bit)", 28, 38000, 255, 65535),
    PANASONIC("Panasonic (48-bit)", 48, 36700, 65535, 255),
    RC5("Philips RC5 (14-bit)", 14, 36000, 31, 127),
    RC6("Philips RC6 (20-bit)", 20, 36000, 255, 255),
    FAN_12BIT("Quạt 12-bit (Symphony/OEM)", 12, 38000, 15, 255),
    RAW("Raw Timing (µs)", 0, 38000, 0, 0),
    PRONTO("Pronto HEX", 0, 38000, 0, 0);

    public final String tenHienThi;
    public final int soBit;
    public final int tanSoMacDinhHz;
    public final int diaChiToiDa;
    public final int lenhToiDa;

    IrProtocol(String tenHienThi, int soBit, int tanSoMacDinhHz, int diaChiToiDa, int lenhToiDa) {
        this.tenHienThi = tenHienThi;
        this.soBit = soBit;
        this.tanSoMacDinhHz = tanSoMacDinhHz;
        this.diaChiToiDa = diaChiToiDa;
        this.lenhToiDa = lenhToiDa;
    }

    public static IrProtocol fromCode(String code) {
        if (code == null) return NEC;
        String c = code.trim().toUpperCase();
        for (IrProtocol p : values()) {
            if (p.name().equals(c)) return p;
        }
        if ("SIRC".equals(c) || "SONY12".equals(c)) return SIRC_12;
        if ("SONY15".equals(c)) return SIRC_15;
        if ("SONY20".equals(c)) return SIRC_20;
        return NEC;
    }

    public static IrProtocol[] scanSupportedProtocols() {
        return new IrProtocol[]{
                SIRC_12, SIRC_15, SIRC_20, NEC, SAMSUNG, LG, PANASONIC, RC5, RC6, FAN_12BIT
        };
    }
}
