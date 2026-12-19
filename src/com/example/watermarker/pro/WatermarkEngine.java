package com.example.watermarker.pro;

import android.content.ContentResolver;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class WatermarkEngine {

    public static Bitmap loadBitmap(ContentResolver cr, Uri uri) {
        try {
            InputStream is = cr.openInputStream(uri);
            if (is == null) return null;
            Bitmap bm = BitmapFactory.decodeStream(is);
            is.close();
            if (bm == null) return null;

            is = cr.openInputStream(uri);
            ExifInterface exif = new ExifInterface(is);
            is.close();
            int orient = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            return orientBitmap(bm, orient);
        } catch (Exception e) {
            return null;
        }
    }

    private static Bitmap orientBitmap(Bitmap bm, int orient) {
        if (orient == ExifInterface.ORIENTATION_NORMAL) return bm;
        Matrix m = new Matrix();
        switch (orient) {
            case ExifInterface.ORIENTATION_ROTATE_90:   m.postRotate(90); break;
            case ExifInterface.ORIENTATION_ROTATE_180:  m.postRotate(180); break;
            case ExifInterface.ORIENTATION_ROTATE_270:  m.postRotate(270); break;
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: m.preScale(-1, 1); break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:   m.preScale(1, -1); break;
            case ExifInterface.ORIENTATION_TRANSPOSE:  m.postRotate(90); m.preScale(-1, 1); break;
            case ExifInterface.ORIENTATION_TRANSVERSE: m.postRotate(270); m.preScale(-1, 1); break;
        }
        Bitmap rotated = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
        if (rotated != bm) bm.recycle();
        return rotated;
    }

    public static String readExifDate(ContentResolver cr, Uri uri, String format) {
        try {
            InputStream is = cr.openInputStream(uri);
            if (is == null) return null;
            ExifInterface exif = new ExifInterface(is);
            is.close();

            String[] tags = {
                ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_DATETIME,
                ExifInterface.TAG_DATETIME_DIGITIZED
            };
            String raw = null;
            for (String t : tags) {
                raw = exif.getAttribute(t);
                if (raw != null) break;
            }
            if (raw == null) return null;
            raw = raw.replace("\u0000", "").trim();

            if (raw.endsWith("Z")) raw = raw.substring(0, raw.length() - 1);
            int tz = raw.lastIndexOf('+');
            if (tz > 10) raw = raw.substring(0, tz);
            tz = raw.lastIndexOf('-');
            if (tz > 10) raw = raw.substring(0, tz);
            raw = raw.replace('T', ' ').replace('-', ':');

            String[] patterns = {"yyyy:MM:dd HH:mm:ss", "yyyy:MM:dd HH:mm", "yyyy:MM:dd"};
            SimpleDateFormat out = new SimpleDateFormat(format, Locale.US);
            for (String p : patterns) {
                try {
                    Date d = new SimpleDateFormat(p, Locale.US).parse(raw);
                    if (d != null) return out.format(d);
                } catch (Exception ignored) {}
            }
            return raw;
        } catch (Exception e) {
            return null;
        }
    }

    public static Bitmap applyWatermark(Bitmap source, Bitmap watermark,
            int opacity, int sizePercent, int positionId, int offsetX, int offsetY) {
        int sw = source.getWidth();
        int sh = source.getHeight();
        int ww = watermark.getWidth();
        int wh = watermark.getHeight();

        float maxDim = Math.max(sw, sh);
        float scale = Math.min(1f, (maxDim * Math.max(1, sizePercent) / 100f) / Math.max(ww, wh));
        if (scale <= 0f) scale = 0.01f;

        Bitmap wm;
        if (scale < 1f) {
            Matrix m = new Matrix();
            m.postScale(scale, scale);
            wm = Bitmap.createBitmap(watermark, 0, 0, ww, wh, m, true);
        } else {
            wm = watermark;
        }

        int wmw = wm.getWidth();
        int wmh = wm.getHeight();

        int x, y;
        if (positionId == R.id.pos_tl) {
            x = offsetX; y = offsetY;
        } else if (positionId == R.id.pos_tr) {
            x = sw - wmw - offsetX; y = offsetY;
        } else if (positionId == R.id.pos_bl) {
            x = offsetX; y = sh - wmh - offsetY;
        } else if (positionId == R.id.pos_c) {
            x = (sw - wmw) / 2; y = (sh - wmh) / 2;
        } else {
            x = sw - wmw - offsetX; y = sh - wmh - offsetY;
        }

        Bitmap result = source.copy(Bitmap.Config.ARGB_8888, true);
        Canvas canvas = new Canvas(result);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setAlpha((int) (Math.max(0, Math.min(100, opacity)) * 2.55f));
        canvas.drawBitmap(wm, Math.max(0, x), Math.max(0, y), paint);
        if (scale < 1f) wm.recycle();
        return result;
    }

    public static void drawOverlay(Canvas canvas, String dateStr, int w, int h, int textSizePct) {
        if (dateStr == null || dateStr.isEmpty()) return;

        int minDim = Math.min(w, h);
        float textSize = Math.max(8, minDim * Math.max(1, textSizePct) / 100f);
        int pad = (int) (minDim * 0.03f);
        int margin = (int) (minDim * 0.02f);

        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(0xFFFFFFFF);
        tp.setTextSize(textSize);
        tp.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));

        Paint.FontMetrics fm = tp.getFontMetrics();
        float lh = (float) Math.ceil(fm.descent - fm.ascent);
        float tw = tp.measureText(dateStr);

        float barL = w - tw - pad * 2 - margin;
        float barT = h - lh - pad * 2 - margin;
        float barR = w - margin;
        float barB = h - margin;

        Paint bg = new Paint();
        bg.setColor(0x80000000);
        canvas.drawRoundRect(barL, barT, barR, barB, 8, 8, bg);

        float tx = barL + pad;
        float ty = barT + pad - fm.ascent;
        canvas.drawText(dateStr, tx, ty, tp);
    }

    public static void walkTree(ContentResolver cr, Uri treeUri, String docId, List<Uri> out) {
        try {
            Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
            Cursor c = cr.query(childrenUri, new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            }, null, null, null);
            if (c == null) return;
            while (c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    walkTree(cr, treeUri, id, out);
                } else if (isImageName(name)) {
                    out.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, id));
                }
            }
            c.close();
        } catch (Exception ignored) {}
    }

    private static boolean isImageName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.US);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png");
    }
}
