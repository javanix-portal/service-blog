package com.javanix.blog.media.internal;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Recognizes the image type from the bytes; the file name and the declared content type are never trusted. */
final class ImageSniffer {

    enum Kind { JPEG, PNG, GIF, WEBP, AVIF, SVG }

    /** @param animatedHint true when the container itself says it is an animation (APNG, animated WebP, AVIF sequence) */
    record Sniffed(Kind kind, boolean animatedHint) {
        boolean raster() { return kind != Kind.SVG; }
    }

    private ImageSniffer() { }

    /** @return the type, or null when the file is none of the supported ones */
    static Sniffed sniff(Path file) throws IOException {
        byte[] head;
        try (InputStream in = Files.newInputStream(file)) {
            head = in.readNBytes(4096);
        }
        if (head.length < 12) return null;
        if (u8(head, 0) == 0xFF && u8(head, 1) == 0xD8 && u8(head, 2) == 0xFF) return new Sniffed(Kind.JPEG, false);
        if (ascii(head, 0, 4).equals("GIF8")) return new Sniffed(Kind.GIF, false);
        if (u8(head, 0) == 0x89 && ascii(head, 1, 3).equals("PNG")) return new Sniffed(Kind.PNG, isApng(file));
        if (ascii(head, 0, 4).equals("RIFF") && ascii(head, 8, 4).equals("WEBP")) {
            boolean animated = ascii(head, 12, 4).equals("VP8X") && head.length > 20 && (u8(head, 20) & 0x02) != 0;
            return new Sniffed(Kind.WEBP, animated);
        }
        if (ascii(head, 4, 4).equals("ftyp")) {
            String brand = ascii(head, 8, 4);
            if (brand.equals("avif")) return new Sniffed(Kind.AVIF, false);
            if (brand.equals("avis")) return new Sniffed(Kind.AVIF, true);
            return null; // HEIC and other ISO base media files are not supported
        }
        if (looksLikeSvg(head)) return new Sniffed(Kind.SVG, false);
        return null;
    }

    /** An animated PNG has an acTL chunk before the first IDAT. */
    private static boolean isApng(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            in.skipNBytes(8);
            byte[] header = new byte[8];
            for (int chunks = 0; chunks < 64; chunks++) {
                if (in.readNBytes(header, 0, 8) < 8) return false;
                long length = ((long) u8(header, 0) << 24) | (u8(header, 1) << 16) | (u8(header, 2) << 8) | u8(header, 3);
                String type = ascii(header, 4, 4);
                if (type.equals("acTL")) return true;
                if (type.equals("IDAT") || type.equals("IEND")) return false;
                in.skipNBytes(length + 4); // data and CRC
            }
            return false;
        }
    }

    private static boolean looksLikeSvg(byte[] head) {
        String text = new String(head, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        text = text.stripLeading();
        if (text.indexOf('\0') >= 0) return false;
        return text.startsWith("<svg") || (text.startsWith("<?xml") || text.startsWith("<!--") || text.startsWith("<!DOCTYPE"))
                && text.contains("<svg");
    }

    private static int u8(byte[] b, int i) { return b[i] & 0xFF; }

    private static String ascii(byte[] b, int offset, int length) {
        return new String(b, offset, Math.min(length, b.length - offset), StandardCharsets.ISO_8859_1);
    }
}
