package com.drtheory.companion.feature.maptools.packs;

import com.drtheory.companion.api.v0.MapPackSource;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** A pack read from a zip file ({@code config/drt-map-pack.zip}); stays open until {@link #close}. */
public final class ZipPackSource implements MapPackSource.Opened {

    private final ZipFile zip;

    public ZipPackSource(ZipFile zip) {
        this.zip = zip;
    }

    @Override
    public List<String> names() {
        List<String> out = new ArrayList<>();
        Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            if (!e.isDirectory()) out.add(e.getName());
        }
        return out;
    }

    @Override
    public byte[] read(String name) throws IOException {
        ZipEntry e = zip.getEntry(name);
        if (e == null) return null;
        try (InputStream in = zip.getInputStream(e)) {
            return in.readAllBytes();
        }
    }

    @Override
    public void close() {
        try {
            zip.close();
        } catch (IOException ignored) {
            // closing a pack that is already gone
        }
    }
}
