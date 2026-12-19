package com.example.watermarker.pro;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.Button;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public class MainActivity extends Activity {

    private static final int REQ_WATERMARK = 100;
    private static final int REQ_FOLDER   = 101;
    private static final int REQ_IMAGES   = 102;

    private TextView tvWatermark, tvFolder, tvImages, tvProgress;
    private Button btnStart, btnOpenFolder;
    private SeekBar seekOpacity, seekSize, seekTextSize;
    private TextView tvOpacity, tvSize, tvTextSize;
    private RadioGroup rgPosition;

    private Uri watermarkUri;
    private Uri folderUri;
    private final ArrayList<Uri> imageUris = new ArrayList<>();

    private SharedPreferences prefs;
    private Thread workerThread;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    private boolean running = false;

    private static final String KEY_WATERMARK = "watermark_uri";
    private static final String KEY_FOLDER    = "folder_uri";
    private static final String KEY_IMAGES    = "image_uris";
    private static final String KEY_OPACITY   = "opacity";
    private static final String KEY_SIZE      = "size";
    private static final String KEY_TEXT_SIZE = "text_size";
    private static final String KEY_POSITION  = "position";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getPreferences(MODE_PRIVATE);

        tvWatermark = findViewById(R.id.tv_watermark);
        tvFolder    = findViewById(R.id.tv_folder);
        tvImages    = findViewById(R.id.tv_images);
        tvProgress  = findViewById(R.id.tv_progress);
        btnStart    = findViewById(R.id.btn_start);
        btnOpenFolder = findViewById(R.id.btn_open_folder);
        seekOpacity = findViewById(R.id.seek_opacity);
        seekSize    = findViewById(R.id.seek_size);
        seekTextSize = findViewById(R.id.seek_text_size);
        tvOpacity   = findViewById(R.id.tv_opacity);
        tvSize      = findViewById(R.id.tv_size);
        tvTextSize  = findViewById(R.id.tv_text_size);
        rgPosition  = findViewById(R.id.rg_position);

        Button btnWatermark = findViewById(R.id.btn_watermark);
        Button btnFolder    = findViewById(R.id.btn_folder);
        Button btnImages    = findViewById(R.id.btn_images);
        Button btnReset     = findViewById(R.id.btn_reset);

        seekOpacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                tvOpacity.setText(p + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        seekSize.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                tvSize.setText(p + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        seekTextSize.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                tvTextSize.setText(p + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        btnWatermark.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickWatermark(); }
        });
        btnFolder.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickFolder(); }
        });
        btnImages.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickImages(); }
        });
        btnReset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { resetSelection(); }
        });
        btnStart.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleStart(); }
        });
        btnOpenFolder.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openResultsFolder(); }
        });

        restoreState();
    }

    private void restoreState() {
        String wm = prefs.getString(KEY_WATERMARK, null);
        if (wm != null) {
            watermarkUri = Uri.parse(wm);
            tvWatermark.setText(fileNameFromUri(watermarkUri));
        }
        String fol = prefs.getString(KEY_FOLDER, null);
        if (fol != null) {
            folderUri = Uri.parse(fol);
            tvFolder.setText(fileNameFromUri(folderUri));
            try {
                getContentResolver().takePersistableUriPermission(folderUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception e) {
                folderUri = null;
                tvFolder.setText(R.string.no_folder);
            }
        }
        Set<String> imgs = prefs.getStringSet(KEY_IMAGES, null);
        if (imgs != null) {
            for (String s : imgs) imageUris.add(Uri.parse(s));
            tvImages.setText(imageUris.size() + " images selected");
        }

        int op = prefs.getInt(KEY_OPACITY, 50);
        seekOpacity.setProgress(op);
        tvOpacity.setText(op + "%");

        int sz = prefs.getInt(KEY_SIZE, 25);
        seekSize.setProgress(sz);
        tvSize.setText(sz + "%");

        int ts = prefs.getInt(KEY_TEXT_SIZE, 5);
        seekTextSize.setProgress(ts);
        tvTextSize.setText(ts + "%");

        int pos = prefs.getInt(KEY_POSITION, R.id.pos_br);
        RadioButton rb = findViewById(pos);
        if (rb != null) rb.setChecked(true);
    }

    private void pickWatermark() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        startActivityForResult(i, REQ_WATERMARK);
    }

    private void pickFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        startActivityForResult(i, REQ_FOLDER);
    }

    private void pickImages() {
        if (Build.VERSION.SDK_INT >= 18) {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(i, REQ_IMAGES);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;

        if (req == REQ_WATERMARK) {
            watermarkUri = data.getData();
            getContentResolver().takePersistableUriPermission(watermarkUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION);
            tvWatermark.setText(fileNameFromUri(watermarkUri));
        } else if (req == REQ_FOLDER) {
            folderUri = data.getData();
            getContentResolver().takePersistableUriPermission(folderUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION);
            tvFolder.setText(fileNameFromUri(folderUri));
            imageUris.clear();
            tvImages.setText(R.string.no_images);
        } else if (req == REQ_IMAGES) {
            if (data.getClipData() != null) {
                int n = data.getClipData().getItemCount();
                for (int i = 0; i < n; i++) {
                    Uri u = data.getClipData().getItemAt(i).getUri();
                    if (!imageUris.contains(u)) {
                        getContentResolver().takePersistableUriPermission(u,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        imageUris.add(u);
                    }
                }
            } else {
                Uri u = data.getData();
                if (u != null && !imageUris.contains(u)) {
                    getContentResolver().takePersistableUriPermission(u,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    imageUris.add(u);
                }
            }
            tvImages.setText(imageUris.size() + " images selected");
            folderUri = null;
            tvFolder.setText(R.string.no_folder);
        }
    }

    private void resetSelection() {
        if (running) {
            Toast.makeText(this, "Cannot reset while processing", Toast.LENGTH_SHORT).show();
            return;
        }
        folderUri = null;
        imageUris.clear();
        tvFolder.setText(R.string.no_folder);
        tvImages.setText(R.string.no_images);
        SharedPreferences.Editor e = prefs.edit();
        e.remove(KEY_FOLDER);
        e.remove(KEY_IMAGES);
        e.apply();
        Toast.makeText(this, R.string.reset_done, Toast.LENGTH_SHORT).show();
    }

    private void toggleStart() {
        if (running) {
            cancelled.set(true);
            btnStart.setText(R.string.btn_cancel);
            return;
        }
        if (watermarkUri == null) {
            Toast.makeText(this, "Select watermark image first", Toast.LENGTH_SHORT).show();
            return;
        }
        saveState();
        startProcessing();
    }

    private void saveState() {
        SharedPreferences.Editor e = prefs.edit();
        if (watermarkUri != null) e.putString(KEY_WATERMARK, watermarkUri.toString());
        else e.remove(KEY_WATERMARK);
        if (folderUri != null) e.putString(KEY_FOLDER, folderUri.toString());
        else e.remove(KEY_FOLDER);
        HashSet<String> uris = new HashSet<>();
        for (Uri u : imageUris) uris.add(u.toString());
        e.putStringSet(KEY_IMAGES, uris);
        e.putInt(KEY_OPACITY, seekOpacity.getProgress());
        e.putInt(KEY_SIZE, seekSize.getProgress());
        e.putInt(KEY_TEXT_SIZE, seekTextSize.getProgress());
        e.putInt(KEY_POSITION, rgPosition.getCheckedRadioButtonId());
        e.apply();
    }

    private void startProcessing() {
        running = true;
        cancelled.set(false);
        btnStart.setText(R.string.btn_cancel);
        tvProgress.setVisibility(View.VISIBLE);
        tvProgress.setText("Starting...");

        final Uri wm = watermarkUri;
        final Uri fol = folderUri;
        final ArrayList<Uri> imgList = new ArrayList<>(imageUris);
        final int opacity = seekOpacity.getProgress();
        final int sizePct = seekSize.getProgress();
        final int textSizePct = seekTextSize.getProgress();
        final int posId = rgPosition.getCheckedRadioButtonId();
        final int offX = 20;
        final int offY = 20;

        if (fol == null && imgList.isEmpty()) {
            Toast.makeText(this, "No images to process", Toast.LENGTH_SHORT).show();
            running = false;
            btnStart.setText(R.string.btn_start);
            tvProgress.setVisibility(View.GONE);
            return;
        }

        final String dateStr = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());

        workerThread = new Thread(new Runnable() {
            @Override public void run() {
                ContentResolver cr = getContentResolver();
                Bitmap watermarkBmp = loadSafeBitmap(cr, wm);

                final ArrayList<Uri> workList = new ArrayList<>();
                if (fol != null) {
                    String docId = android.provider.DocumentsContract.getTreeDocumentId(fol);
                    WatermarkEngine.walkTree(cr, fol, docId, workList);
                }
                workList.addAll(imgList);

                if (workList.isEmpty()) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            Toast.makeText(MainActivity.this, "No images found", Toast.LENGTH_SHORT).show();
                            finishRun();
                        }
                    });
                    return;
                }
                if (watermarkBmp == null) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            Toast.makeText(MainActivity.this, "Failed to load watermark", Toast.LENGTH_SHORT).show();
                            finishRun();
                        }
                    });
                    return;
                }

                final int total = workList.size();
                for (int i = 0; i < total; i++) {
                    if (cancelled.get()) break;
                    final Uri src = workList.get(i);
                    final int idx = i;
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            tvProgress.setText((idx + 1) + " / " + total);
                        }
                    });

                    try {
                        Bitmap source = WatermarkEngine.loadBitmap(cr, src);
                        if (source == null) continue;

                        String exifDate = WatermarkEngine.readExifDate(cr, src, "yyyy-MM-dd HH:mm");
                        String label = (exifDate != null) ? exifDate : dateStr;

                        Bitmap result = WatermarkEngine.applyWatermark(source, watermarkBmp, opacity, sizePct, posId, offX, offY);
                        if (result != null) {
                            Canvas c = new Canvas(result);
                            WatermarkEngine.drawOverlay(c, label, result.getWidth(), result.getHeight(), textSizePct);
                            saveToMediaStore(cr, result, src);
                            result.recycle();
                        }
                        source.recycle();
                    } catch (Exception e) {
                        // skip problematic file
                    }
                }

                if (watermarkBmp != null && !watermarkBmp.isRecycled()) watermarkBmp.recycle();

                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (cancelled.get()) {
                            tvProgress.setText("Cancelled");
                        } else {
                            tvProgress.setText("Done – " + total + " images");
                            btnOpenFolder.setEnabled(true);
                        }
                        finishRun();
                    }
                });
            }
        });
        workerThread.start();
    }

    private void finishRun() {
        running = false;
        btnStart.setText(R.string.btn_start);
    }

    private void openResultsFolder() {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            "primary:Pictures/Watermarker"
        ), "vnd.android.document/directory");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "Cannot open folder", Toast.LENGTH_SHORT).show();
        }
    }

    private void saveToMediaStore(ContentResolver cr, Bitmap bmp, Uri src) {
        String name = "watermark_" + System.currentTimeMillis() + ".jpg";
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Watermarker");

        Uri outUri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
        if (outUri == null) {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_PICTURES), "Watermarker");
            dir.mkdirs();
            File f = new File(dir, name);
            try {
                FileOutputStream fos = new FileOutputStream(f);
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, fos);
                fos.close();
            } catch (Exception e) {
                // fallback failed
            }
            return;
        }
        try {
            OutputStream os = cr.openOutputStream(outUri);
            if (os != null) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, os);
                os.close();
            }
        } catch (Exception e) {
            // failed to write
        }
    }

    private String fileNameFromUri(Uri uri) {
        try {
            Cursor c = getContentResolver().query(uri, null, null, null, null);
            if (c != null) {
                try {
                    int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0 && c.moveToFirst()) return c.getString(idx);
                } finally {
                    c.close();
                }
            }
        } catch (Exception ignored) {}
        String path = uri.getLastPathSegment();
        if (path != null) {
            try {
                path = java.net.URLDecoder.decode(path, "UTF-8");
            } catch (Exception ignored) {}
        }
        return path != null ? path : uri.toString();
    }

    private Bitmap loadSafeBitmap(ContentResolver cr, Uri uri) {
        try {
            InputStream is = cr.openInputStream(uri);
            if (is == null) return null;
            Bitmap bm = BitmapFactory.decodeStream(is);
            is.close();
            return bm;
        } catch (Exception e) {
            return null;
        }
    }
}
