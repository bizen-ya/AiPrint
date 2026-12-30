package org.bizen.aiprint.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Size;
import java.io.File;
import java.io.IOException;

/** Demande une photo à l'appareil photo ou à la galerie, et l'ouvre hors de l'écran. La copie prêtée à l'appareil photo est effacée aussitôt. */
abstract class PhotoSource<T> {
    private final Activity activity;
    private final int camera, gallery;

    PhotoSource(Activity activity, int cameraRequest, int galleryRequest) {
        this.activity = activity;
        camera = cameraRequest;
        gallery = galleryRequest;
    }

    /** Hors du fil de l'écran. */
    abstract T prepare(ImageDecoder.Source source) throws IOException;

    /** Sur le fil de l'écran, avec null si le fichier n'a pas pu être ouvert. */
    abstract void ready(T photo);

    abstract void unavailable();

    void camera() {
        PhotoProvider.file(activity).delete();
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, PhotoProvider.PHOTO)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("", PhotoProvider.PHOTO)); // porte aussi l'autorisation d'écrire
        start(i, camera);
    }

    void gallery() {
        start(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), gallery);
    }

    private void start(Intent i, int request) {
        try {
            activity.startActivityForResult(i, request);
        } catch (ActivityNotFoundException e) {
            unavailable();
        }
    }

    /** À appeler depuis onActivityResult de l'écran. */
    void onResult(int request, int result, Intent data) {
        if (request != camera && request != gallery) return;
        final File taken = PhotoProvider.file(activity);
        if (result != Activity.RESULT_OK || request == gallery && (data == null || data.getData() == null)) {
            taken.delete();
            return;
        }
        final ImageDecoder.Source source = request == camera ? ImageDecoder.createSource(taken)
                : ImageDecoder.createSource(activity.getContentResolver(), data.getData());
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread("photo") {
            @Override public void run() {
                T photo = null;
                try {
                    photo = prepare(source);
                } catch (IOException | RuntimeException | OutOfMemoryError e) {
                    // signalé par ready(null)
                } finally {
                    taken.delete();
                }
                final T done = photo;
                main.post(new Runnable() {
                    @Override public void run() { if (!activity.isDestroyed()) ready(done); }
                });
            }
        }.start();
    }

    /** Photo à l'endroit, dont le petit côté ne dépasse pas {@code side} points. */
    static Bitmap decode(ImageDecoder.Source source, final int side) throws IOException {
        return ImageDecoder.decodeBitmap(source, new ImageDecoder.OnHeaderDecodedListener() {
            @Override public void onHeaderDecoded(ImageDecoder d, ImageDecoder.ImageInfo info, ImageDecoder.Source s) {
                d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                Size size = info.getSize();
                float k = side / (float) Math.min(size.getWidth(), size.getHeight());
                if (k < 1) d.setTargetSize(Math.max(side, Math.round(size.getWidth() * k)),
                        Math.max(side, Math.round(size.getHeight() * k)));
            }
        });
    }
}
