package com.universal.irstudio.ir;

import java.util.ArrayList;
import java.util.List;

/**
 * Bộ phân tích Raw Timing (µs) và Pronto HEX (chuẩn 0000) kèm cảnh báo nhầm đơn vị ms/µs.
 */
public final class RawProntoParser {

    public static final class ParsedSignal {
        public final int tanSoHz;
        public final int[] patternUs;
        public final String canhBao;

        public ParsedSignal(int tanSoHz, int[] patternUs, String canhBao) {
            this.tanSoHz = tanSoHz;
            this.patternUs = patternUs;
            this.canhBao = canhBao;
        }
    }

    private RawProntoParser() {}

    public static ParsedSignal parseProntoHex(String prontoHex, int repeatCount) {
        if (prontoHex == null || prontoHex.trim().isEmpty()) {
            throw new IllegalArgumentException("Chuỗi Pronto HEX đang để trống.");
        }
        String[] tokens = prontoHex.trim().split("[\\s,;]+");
        if (tokens.length < 6) {
            throw new IllegalArgumentException("Chuỗi Pronto HEX quá ngắn (cần tối thiểu 6 từ hex).");
        }
        int[] words = new int[tokens.length];
        for (int i = 0; i < tokens.length; i++) {
            try {
                words[i] = Integer.parseInt(tokens[i], 16);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Từ hex không hợp lệ tại vị trí " + i + ": " + tokens[i]);
            }
        }
        if (words[0] != 0x0000) {
            throw new IllegalArgumentException("Chỉ hỗ trợ Pronto HEX dạng 0000 (học thô), nhận: " + tokens[0]);
        }
        if (words[1] <= 0) {
            throw new IllegalArgumentException("Mã tần số Pronto không hợp lệ: " + tokens[1]);
        }

        int carrierHz = (int) Math.round(1_000_000.0 / (words[1] * 0.241246));
        double tickUs = 1_000_000.0 / carrierHz;
        int oncePairs = words[2];
        int repPairs = words[3];
        int needed = 4 + (oncePairs + repPairs) * 2;
        if (words.length < needed) {
            throw new IllegalArgumentException("Pronto HEX thiếu dữ liệu: cần " + needed + " từ, nhận " + words.length);
        }

        int reps = Math.max(1, Math.min(repeatCount, 8));
        List<Integer> out = new ArrayList<>();
        int onceLen = oncePairs * 2;
        for (int i = 0; i < onceLen; i++) {
            out.add(Math.max(20, (int) Math.round(words[4 + i] * tickUs)));
        }
        int repStart = 4 + onceLen;
        int repLen = repPairs * 2;
        if (repLen > 0) {
            for (int r = 0; r < reps; r++) {
                for (int i = 0; i < repLen; i++) {
                    out.add(Math.max(20, (int) Math.round(words[repStart + i] * tickUs)));
                }
            }
        }
        if (out.size() < 2) {
            throw new IllegalArgumentException("Pronto HEX không chứa cặp xung Mark/Space nào.");
        }
        int[] arr = new int[out.size()];
        for (int i = 0; i < out.size(); i++) arr[i] = out.get(i);
        return new ParsedSignal(carrierHz, arr, null);
    }

    public static ParsedSignal parseRawTimingUs(String rawText, int carrierHz) {
        if (rawText == null || rawText.trim().isEmpty()) {
            throw new IllegalArgumentException("Chuỗi Raw Timing (µs) đang để trống.");
        }
        if (carrierHz < 15000 || carrierHz > 100000) {
            throw new IllegalArgumentException("Tần số sóng mang ngoài phạm vi hợp lệ (15000..100000 Hz): " + carrierHz);
        }
        String cleaned = rawText.replace("[", " ").replace("]", " ").trim();
        String[] tokens = cleaned.split("[\\s,;]+");
        List<Integer> list = new ArrayList<>();
        int smallCount = 0;
        for (String t : tokens) {
            if (t.isEmpty()) continue;
            int v;
            try {
                v = Integer.parseInt(t);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Giá trị không phải số nguyên (µs): " + t);
            }
            if (v <= 0) {
                throw new IllegalArgumentException("Thời lượng xung phải > 0 µs (nhận: " + v + ")");
            }
            if (v < 100) smallCount++;
            list.add(v);
        }
        if (list.size() < 2) {
            throw new IllegalArgumentException("Raw Timing cần ít nhất 2 xung (Mark, Space).");
        }
        if (list.size() % 2 != 0) {
            list.add(30000);
        }
        int[] arr = new int[list.size()];
        for (int i = 0; i < list.size(); i++) arr[i] = list.get(i);
        String warn = (smallCount > list.size() / 2)
                ? "CẢNH BÁO: Nhiều giá trị < 100 µs — hãy kiểm tra xem có bị nhầm đơn vị ms thành µs không!"
                : null;
        return new ParsedSignal(carrierHz, arr, warn);
    }
}
