package com.ximanta.reelvault;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.function.BooleanSupplier;
import java.util.concurrent.CancellationException;

final class Mp4Copy {
    static final long LIMIT_BYTES = 512L * 1024 * 1024;
    private static final int PREFIX_BYTES = 16;

    static final class UnsupportedFile extends IOException {}
    static final class TooLarge extends IOException {}

    private Mp4Copy() {}

    static byte[] readHeader(InputStream source, BooleanSupplier active) throws IOException {
        byte[] header = new byte[PREFIX_BYTES];
        for (int offset = 0; offset < header.length;) {
            checkActive(active);
            int read = source.read(header, offset, header.length - offset);
            if (read <= 0) throw new UnsupportedFile();
            offset += read;
        }
        long boxLength = 0;
        for (int i = 0; i < 4; i++) boxLength = (boxLength << 8) | (header[i] & 255);
        if (boxLength < 16 || boxLength > 65536 || boxLength % 4 != 0
                || header[4] != 'f' || header[5] != 't' || header[6] != 'y' || header[7] != 'p') {
            throw new UnsupportedFile();
        }
        return header;
    }

    static void write(InputStream source, OutputStream destination, byte[] header, long limit,
                      BooleanSupplier active) throws IOException {
        checkActive(active);
        if (header.length > limit) throw new TooLarge();
        byte[] buffer = new byte[64 * 1024];
        long total = header.length;
        destination.write(header);
        while (true) {
            checkActive(active);
            int size = source.read(buffer);
            if (size == -1) break;
            if (size == 0) throw new IOException("Provider returned no data");
            if (size > limit - total) throw new TooLarge();
            destination.write(buffer, 0, size);
            total += size;
        }
        long boxLength = 0;
        for (int i = 0; i < 4; i++) boxLength = (boxLength << 8) | (header[i] & 255);
        if (total <= boxLength) throw new EOFException("Incomplete MP4");
        checkActive(active);
    }

    private static void checkActive(BooleanSupplier active) {
        if (!active.getAsBoolean()) throw new CancellationException();
    }
}
