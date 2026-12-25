package org.bizen.aiprint.printer;

/** Image 1 bit par point : 1 = noir, bit de poids fort à gauche. C'est ce que chauffe la tête. */
public final class MonoImage {
    public final int width;
    public final int height;
    public final int stride;
    public final byte[] data;

    public MonoImage(int width, int height) {
        if (width <= 0 || height < 0) throw new IllegalArgumentException(width + "x" + height);
        this.width = width;
        this.height = height;
        this.stride = (width + 7) / 8;
        this.data = new byte[stride * height];
    }

    public boolean get(int x, int y) {
        return (data[y * stride + (x >> 3)] & (0x80 >> (x & 7))) != 0;
    }

    public void set(int x, int y) {
        data[y * stride + (x >> 3)] |= (byte) (0x80 >> (x & 7));
    }

    public void fillRect(int left, int top, int right, int bottom) {
        for (int y = Math.max(0, top); y < Math.min(height, bottom); y++)
            for (int x = Math.max(0, left); x < Math.min(width, right); x++) set(x, y);
    }

    /** Copie une image de même largeur à la ligne {@code top}. */
    public void paste(MonoImage src, int top) {
        if (src.width != width) throw new IllegalArgumentException("largeurs différentes");
        System.arraycopy(src.data, 0, data, top * stride, src.data.length);
    }
}
