package com.universal.irstudio.ir;

import com.universal.irstudio.model.IrProtocol;

import java.util.ArrayList;
import java.util.List;

/**
 * Bộ mã hóa hồng ngoại đa giao thức chuẩn Embedded IR.
 * TẤT CẢ thời lượng xung tuyệt đối tính bằng micro giây (µs), xen kẽ Mark / Space.
 * Hỗ trợ: Sony SIRC (12/15/20-bit), NEC (chuẩn & mở rộng), Samsung32, LG28, Panasonic (Kaseikyo 48-bit), Philips RC5 & RC6.
 */
public final class UniversalIrEncoder {

    private static int rcToggleBit = 0;

    private UniversalIrEncoder() {}

    public static void validate(IrProtocol protocol, int address, int command) {
        if (protocol == null || protocol == IrProtocol.RAW || protocol == IrProtocol.PRONTO) {
            throw new IllegalArgumentException("Giao thức không hỗ trợ mã hóa Địa chỉ/Lệnh: " + protocol);
        }
        if (address < 0 || address > protocol.diaChiToiDa) {
            throw new IllegalArgumentException(
                    protocol.tenHienThi + ": địa chỉ phải trong [0.." + protocol.diaChiToiDa + "], nhận " + address);
        }
        if (command < 0 || command > protocol.lenhToiDa) {
            throw new IllegalArgumentException(
                    protocol.tenHienThi + ": mã lệnh phải trong [0.." + protocol.lenhToiDa + "], nhận " + command);
        }
    }

    public static int[] encode(IrProtocol protocol, int address, int command, int repeatCount) {
        validate(protocol, address, command);
        int reps = Math.max(1, Math.min(repeatCount, 8));
        switch (protocol) {
            case SIRC_12:
                return encodeSirc(12, address, command, reps);
            case SIRC_15:
                return encodeSirc(15, address, command, reps);
            case SIRC_20:
                return encodeSirc(20, address, command, reps);
            case NEC:
                return encodeNec(address, command, reps);
            case SAMSUNG:
                return encodeSamsung(address, command, reps);
            case LG:
                return encodeLg28(address, command, reps);
            case PANASONIC:
                return encodePanasonic48(address, command, reps);
            case RC5:
                return encodeRc5(address, command, reps);
            case RC6:
                return encodeRc6(address, command, reps);
            case FAN_12BIT:
                return encodeFan12Bit(address, command, reps);
            default:
                throw new IllegalArgumentException("Chưa hỗ trợ giao thức: " + protocol);
        }
    }

    // 1. Sony SIRC 12/15/20-bit (LSB-first, 40 kHz, frame period 45000 µs)
    private static int[] encodeSirc(int bits, int address, int command, int reps) {
        int addrBits = bits - 7;
        int payload = (command & 0x7F) | ((address & ((1 << addrBits) - 1)) << 7);
        int frameLen = 2 * (1 + bits);
        int[] frame = new int[frameLen];
        int idx = 0;
        int dur = 0;

        frame[idx++] = 2400; dur += 2400;
        frame[idx++] = 600;  dur += 600;

        for (int b = 0; b < bits; b++) {
            int mark = (((payload >> b) & 1) == 1) ? 1200 : 600;
            frame[idx++] = mark; dur += mark;
            if (b < bits - 1) {
                frame[idx++] = 600; dur += 600;
            } else {
                frame[idx++] = Math.max(12000, 45000 - dur);
            }
        }
        return repeatFrame(frame, reps);
    }

    // 2. NEC 32-bit (LSB-first, 38 kHz). Tự động dùng NEC mở rộng 16-bit nếu address > 255.
    private static int[] encodeNec(int address, int command, int reps) {
        int b0 = address & 0xFF;
        int b1 = (address > 0xFF) ? ((address >> 8) & 0xFF) : ((~b0) & 0xFF);
        int b2 = command & 0xFF;
        int b3 = (~b2) & 0xFF;
        long data = (b0 & 0xFFL) | ((b1 & 0xFFL) << 8) | ((b2 & 0xFFL) << 16) | ((b3 & 0xFFL) << 24);
        return encodePulseDistanceLsb(9000, 4500, 560, 1690, 560, data, 32, 40000, reps);
    }

    // 3. Samsung 32-bit (LSB-first, 38 kHz, header 4500/4500 µs, addr lặp 2 lần)
    private static int[] encodeSamsung(int address, int command, int reps) {
        int b0 = address & 0xFF;
        int b1 = (address > 0xFF) ? ((address >> 8) & 0xFF) : b0;
        int b2 = command & 0xFF;
        int b3 = (~b2) & 0xFF;
        long data = (b0 & 0xFFL) | ((b1 & 0xFFL) << 8) | ((b2 & 0xFFL) << 16) | ((b3 & 0xFFL) << 24);
        return encodePulseDistanceLsb(4500, 4500, 560, 1690, 560, data, 32, 46000, reps);
    }

    // 4. LG 28-bit (MSB-first, 38 kHz): 8-bit addr + 16-bit cmd + 4-bit checksum
    private static int[] encodeLg28(int address, int command, int reps) {
        int c0 = (command >> 12) & 0xF;
        int c1 = (command >> 8) & 0xF;
        int c2 = (command >> 4) & 0xF;
        int c3 = command & 0xF;
        int checksum = (c0 + c1 + c2 + c3) & 0xF;
        long data = ((address & 0xFFL) << 20) | ((command & 0xFFFFL) << 4) | (checksum & 0xFL);

        List<Integer> frame = new ArrayList<>(62);
        frame.add(9000);
        frame.add(4500);
        for (int b = 27; b >= 0; b--) {
            frame.add(560);
            frame.add((((data >> b) & 1L) == 1L) ? 1690 : 560);
        }
        frame.add(560);
        frame.add(40000);
        return repeatFrame(toArray(frame), reps);
    }

    // 5. Panasonic Kaseikyo 48-bit (LSB-first, 36.7 kHz): OEM 0x02, 0x20 + dev + subdev + cmd + xor
    private static int[] encodePanasonic48(int address, int command, int reps) {
        int dev = address & 0xFF;
        int sub = (address >> 8) & 0xFF;
        int cmd = command & 0xFF;
        int xor = (dev ^ sub ^ cmd) & 0xFF;
        int[] bytes = new int[]{0x02, 0x20, dev, sub, cmd, xor};

        List<Integer> frame = new ArrayList<>(102);
        frame.add(3500);
        frame.add(1750);
        for (int by : bytes) {
            for (int b = 0; b < 8; b++) {
                frame.add(435);
                frame.add((((by >> b) & 1) == 1) ? 1305 : 435);
            }
        }
        frame.add(435);
        frame.add(74000);
        return repeatFrame(toArray(frame), reps);
    }

    // 6. Philips RC5 14-bit Manchester (MSB-first, 36 kHz, unit = 889 µs)
    private static int[] encodeRc5(int address, int command, int reps) {
        rcToggleBit ^= 1;
        int s1 = 1;
        int s2 = (command < 64) ? 1 : 0; // Field bit đảo ngược cho lệnh >= 64 (RC5X)
        int bits14 = (s1 << 13) | (s2 << 12) | (rcToggleBit << 11)
                | ((address & 0x1F) << 6) | (command & 0x3F);

        List<Integer> pulses = new ArrayList<>(32);
        boolean currentMark = false;
        boolean started = false;

        for (int b = 13; b >= 0; b--) {
            boolean isOne = ((bits14 >> b) & 1) == 1;
            // RC5: bit 1 = Space(889) + Mark(889), bit 0 = Mark(889) + Space(889)
            boolean firstMark = !isOne;
            boolean secondMark = isOne;

            if (!started) {
                if (firstMark) {
                    pulses.add(889);
                    currentMark = true;
                    started = true;
                }
            } else {
                appendManchesterHalf(pulses, firstMark, currentMark, 889);
                currentMark = firstMark;
            }

            if (!started) {
                if (secondMark) {
                    pulses.add(889);
                    currentMark = true;
                    started = true;
                }
            } else {
                appendManchesterHalf(pulses, secondMark, currentMark, 889);
                currentMark = secondMark;
            }
        }
        // Đảm bảo kết thúc bằng khoảng trống (Space) đủ dài giữa các khung (~89 ms)
        if (pulses.size() % 2 == 1) {
            pulses.add(89000);
        } else {
            pulses.set(pulses.size() - 1, pulses.get(pulses.size() - 1) + 89000);
        }
        return repeatFrame(toArray(pulses), reps);
    }

    // 7. Philips RC6 Mode 0 (20-bit Manchester, MSB-first, 36 kHz, unit = 444 µs)
    private static int[] encodeRc6(int address, int command, int reps) {
        rcToggleBit ^= 1;
        List<Integer> pulses = new ArrayList<>(54);
        // Leader: 6T Mark (2666 µs) + 2T Space (889 µs)
        pulses.add(2666);
        pulses.add(889);
        boolean currentMark = false;

        // Start bit (1) + 3 Mode bits (000)
        int[] headerBits = new int[]{1, 0, 0, 0};
        for (int bit : headerBits) {
            currentMark = appendRc6Bit(pulses, bit == 1, currentMark, 444);
        }
        // Trailer bit (2T = 889 µs mỗi nửa)
        currentMark = appendRc6Bit(pulses, rcToggleBit == 1, currentMark, 889);

        // 8-bit address + 8-bit command (MSB-first)
        int payload = ((address & 0xFF) << 8) | (command & 0xFF);
        for (int b = 15; b >= 0; b--) {
            boolean isOne = ((payload >> b) & 1) == 1;
            currentMark = appendRc6Bit(pulses, isOne, currentMark, 444);
        }

        if (pulses.size() % 2 == 1) {
            pulses.add(60000);
        } else {
            pulses.set(pulses.size() - 1, pulses.get(pulses.size() - 1) + 60000);
        }
        return repeatFrame(toArray(pulses), reps);
    }

    // 8. Quạt / Quạt hơi nước 12-bit (Symphony / Kadeer / Midea Fan, 38 kHz, MSB-first)
    // Bit 1: Mark 1250 µs + Space 420 µs; Bit 0: Mark 420 µs + Space 1250 µs; Gap 8000 µs
    private static int[] encodeFan12Bit(int address, int command, int reps) {
        int payload12 = ((address & 0x0F) << 8) | (command & 0xFF);
        int[] frame = new int[24];
        int idx = 0;
        for (int b = 11; b >= 0; b--) {
            boolean isOne = ((payload12 >> b) & 1) == 1;
            frame[idx++] = isOne ? 1250 : 420;
            frame[idx++] = (b == 0) ? 8000 : (isOne ? 420 : 1250);
        }
        return repeatFrame(frame, Math.max(3, reps));
    }

    private static boolean appendRc6Bit(List<Integer> pulses, boolean isOne, boolean currentMark, int halfUs) {
        // RC6: bit 1 = Mark + Space, bit 0 = Space + Mark
        boolean firstMark = isOne;
        boolean secondMark = !isOne;
        appendManchesterHalf(pulses, firstMark, currentMark, halfUs);
        appendManchesterHalf(pulses, secondMark, firstMark, halfUs);
        return secondMark;
    }

    private static void appendManchesterHalf(List<Integer> pulses, boolean isMark, boolean currentMark, int durationUs) {
        if (isMark == currentMark) {
            int lastIdx = pulses.size() - 1;
            pulses.set(lastIdx, pulses.get(lastIdx) + durationUs);
        } else {
            pulses.add(durationUs);
        }
    }

    private static int[] encodePulseDistanceLsb(
            int headerMark, int headerSpace, int bitMark, int oneSpace, int zeroSpace,
            long data, int bitCount, int gapUs, int reps
    ) {
        int[] frame = new int[2 + bitCount * 2 + 2];
        int idx = 0;
        frame[idx++] = headerMark;
        frame[idx++] = headerSpace;
        for (int b = 0; b < bitCount; b++) {
            frame[idx++] = bitMark;
            frame[idx++] = (((data >> b) & 1L) == 1L) ? oneSpace : zeroSpace;
        }
        frame[idx++] = bitMark;
        frame[idx] = gapUs;
        return repeatFrame(frame, reps);
    }

    private static int[] repeatFrame(int[] singleFrame, int reps) {
        if (reps <= 1) return singleFrame;
        int[] full = new int[singleFrame.length * reps];
        for (int r = 0; r < reps; r++) {
            System.arraycopy(singleFrame, 0, full, r * singleFrame.length, singleFrame.length);
        }
        return full;
    }

    private static int[] toArray(List<Integer> list) {
        int[] arr = new int[list.size()];
        for (int i = 0; i < list.size(); i++) arr[i] = list.get(i);
        return arr;
    }
}
