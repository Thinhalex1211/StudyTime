package com.studytime.app;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.widget.ImageView;
import android.widget.TextView;
import android.view.View;
import androidx.exifinterface.media.ExifInterface;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

final class AvatarImage {
    private static final int EDGE = 384;

    private AvatarImage() { }

    static byte[] fromUri(ContentResolver resolver, Uri uri) throws IOException {
        Bitmap source = Build.VERSION.SDK_INT >= 28
                ? decodeModern(resolver, uri) : decodeCompatible(resolver, uri);
        if (source == null) throw new IOException("Ảnh không đọc được.");
        int side = Math.min(source.getWidth(), source.getHeight());
        Bitmap square = Bitmap.createBitmap(source, (source.getWidth() - side) / 2,
                (source.getHeight() - side) / 2, side, side);
        Bitmap avatar = side > EDGE ? Bitmap.createScaledBitmap(square, EDGE, EDGE, true) : square;
        try (ByteArrayOutputStream encoded = new ByteArrayOutputStream()) {
            if (!avatar.compress(Bitmap.CompressFormat.JPEG, 87, encoded)) {
                throw new IOException("Ảnh không lưu được.");
            }
            return encoded.toByteArray();
        } finally {
            if (avatar != square) avatar.recycle();
            if (square != source) square.recycle();
            source.recycle();
        }
    }

    @androidx.annotation.RequiresApi(28)
    private static Bitmap decodeModern(ContentResolver resolver, Uri uri) throws IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri), (decoder, info, source) -> {
            int max = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
            int sample = Math.max(1, (int) Math.ceil(max / 1200.0));
            decoder.setTargetSampleSize(sample);
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
    }

    private static Bitmap decodeCompatible(ContentResolver resolver, Uri uri) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream source = resolver.openInputStream(uri)) {
            BitmapFactory.decodeStream(source, null, options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException("Ảnh không đọc được.");
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 1200) {
            options.inSampleSize *= 2;
        }
        Bitmap picture;
        try (InputStream source = resolver.openInputStream(uri)) {
            picture = BitmapFactory.decodeStream(source, null, options);
        }
        if (picture == null) return null;
        try (InputStream source = resolver.openInputStream(uri)) {
            ExifInterface exif = new ExifInterface(source);
            if (exif.isFlipped() || exif.getRotationDegrees() != 0) {
                android.graphics.Matrix transform = new android.graphics.Matrix();
                if (exif.isFlipped()) transform.postScale(-1f, 1f);
                transform.postRotate(exif.getRotationDegrees());
                Bitmap rotated = Bitmap.createBitmap(picture, 0, 0, picture.getWidth(), picture.getHeight(), transform, true);
                if (rotated != picture) picture.recycle();
                return rotated;
            }
        } catch (IOException ignored) {
            // The image itself is usable when it has no readable EXIF metadata.
        }
        return picture;
    }

    static void show(ImageView image, TextView initials, byte[] data, String fallback) {
        Bitmap photo = data == null ? null : BitmapFactory.decodeByteArray(data, 0, data.length);
        image.setImageBitmap(photo);
        image.setVisibility(photo == null ? View.GONE : View.VISIBLE);
        initials.setText(fallback);
        initials.setVisibility(photo == null ? View.VISIBLE : View.GONE);
        View frame = (View) image.getParent();
        frame.setClipToOutline(true);
    }
}
