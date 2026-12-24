package com.drtheory.companion.feature.map;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Minimal PNG reader / writer for square-or-not RGBA 8-bit images, so tile IO needs neither AWT / ImageIO nor
 * Minecraft's native image on the IO thread. Writes filter 0 rows; reads all five row filters (non-interlaced RGBA8 only).
 * Pixels are ARGB ints (0xAARRGGBB).
 */
public final class PngCodec {

    private static final byte[] SIG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    public static byte[] encode(int[] argb, int w, int h) throws IOException {
        if (argb.length != w * h) throw new IllegalArgumentException("size mismatch");
        byte[] raw = new byte[(w * 4 + 1) * h];
        int o = 0;
        for (int y = 0; y < h; y++) {
            raw[o++] = 0;
            for (int x = 0; x < w; x++) {
                int p = argb[y * w + x];
                raw[o++] = (byte) (p >> 16);
                raw[o++] = (byte) (p >> 8);
                raw[o++] = (byte) p;
                raw[o++] = (byte) (p >>> 24);
            }
        }
        Deflater d = new Deflater(6);
        d.setInput(raw);
        d.finish();
        ByteArrayOutputStream z = new ByteArrayOutputStream(raw.length / 4);
        byte[] buf = new byte[65536];
        while (!d.finished()) z.write(buf, 0, d.deflate(buf));
        d.end();
        ByteArrayOutputStream out = new ByteArrayOutputStream(z.size() + 100);
        out.write(SIG);
        ByteBuffer ihdr = ByteBuffer.allocate(13);
        ihdr.putInt(w)
                .putInt(h)
                .put((byte) 8)
                .put((byte) 6)
                .put((byte) 0)
                .put((byte) 0)
                .put((byte) 0);
        chunk(out, "IHDR", ihdr.array());
        chunk(out, "IDAT", z.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    /** Result of {@link #decode}: pixels (ARGB) and size. */
    public record Image(int[] argb, int width, int height) {}

    public static Image decode(byte[] png) throws IOException {
        if (png.length < 8 + 25) throw new IOException("too short");
        for (int i = 0; i < 8; i++) if (png[i] != SIG[i]) throw new IOException("not a PNG");
        ByteBuffer b = ByteBuffer.wrap(png);
        b.position(8);
        int w = 0, h = 0;
        ByteArrayOutputStream idat = new ByteArrayOutputStream();
        while (b.remaining() >= 12) {
            int len = b.getInt();
            if (len < 0 || len > b.remaining() - 8) throw new IOException("bad chunk length");
            byte[] t = new byte[4];
            b.get(t);
            String type = new String(t, StandardCharsets.US_ASCII);
            byte[] data = new byte[len];
            b.get(data);
            b.getInt(); // crc (not verified: zlib's adler catches damaged data)
            if (type.equals("IHDR")) {
                ByteBuffer hb = ByteBuffer.wrap(data);
                w = hb.getInt();
                h = hb.getInt();
                if (hb.get() != 8 || hb.get() != 6 || hb.get() != 0 || hb.get() != 0 || hb.get() != 0)
                    throw new IOException("only non-interlaced RGBA8");
                if (w <= 0 || h <= 0 || (long) w * h > 1 << 26) throw new IOException("bad size");
            } else if (type.equals("IDAT")) idat.write(data);
            else if (type.equals("IEND")) break;
        }
        if (w == 0) throw new IOException("no IHDR");
        int stride = w * 4;
        byte[] raw = new byte[(stride + 1) * h];
        Inflater inf = new Inflater();
        try {
            inf.setInput(idat.toByteArray());
            int n = 0;
            while (n < raw.length) {
                int r = inf.inflate(raw, n, raw.length - n);
                if (r == 0 && (inf.finished() || inf.needsInput() || inf.needsDictionary())) break;
                n += r;
            }
            if (n < raw.length) throw new IOException("truncated image data");
        } catch (DataFormatException e) {
            throw new IOException("bad zlib data", e);
        } finally {
            inf.end();
        }
        byte[] cur = new byte[stride], prev = new byte[stride];
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            int f = raw[y * (stride + 1)];
            System.arraycopy(raw, y * (stride + 1) + 1, cur, 0, stride);
            for (int i = 0; i < stride; i++) {
                int a = i >= 4 ? cur[i - 4] & 0xFF : 0,
                        up = prev[i] & 0xFF,
                        c = i >= 4 ? prev[i - 4] & 0xFF : 0,
                        x = cur[i] & 0xFF;
                switch (f) {
                    case 0:
                        break;
                    case 1:
                        x += a;
                        break;
                    case 2:
                        x += up;
                        break;
                    case 3:
                        x += (a + up) >> 1;
                        break;
                    case 4:
                        x += paeth(a, up, c);
                        break;
                    default:
                        throw new IOException("bad filter " + f);
                }
                cur[i] = (byte) x;
            }
            for (int x = 0; x < w; x++) {
                int i = x * 4;
                out[y * w + x] = (cur[i + 3] & 0xFF) << 24
                        | (cur[i] & 0xFF) << 16
                        | (cur[i + 1] & 0xFF) << 8
                        | (cur[i + 2] & 0xFF);
            }
            byte[] t = prev;
            prev = cur;
            cur = t;
        }
        return new Image(out, w, h);
    }

    private static int paeth(int a, int b, int c) {
        int p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        return pa <= pb && pa <= pc ? a : pb <= pc ? b : c;
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) throws IOException {
        byte[] t = type.getBytes(StandardCharsets.US_ASCII);
        out.write(ByteBuffer.allocate(4).putInt(data.length).array());
        out.write(t);
        out.write(data);
        CRC32 crc = new CRC32();
        crc.update(t);
        crc.update(data);
        out.write(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }

    private PngCodec() {}
}
