package com.example.minimallauncher;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.ColorUtils;
import androidx.palette.graphics.Palette;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private PackageManager packageManager;
    private List<AppDetail> allApps;
    private List<AppDetail> filteredApps;
    private ArrayAdapter<String> adapter;
    private List<String> appNames;

    private ImageView wallpaperView;
    private View scrimOverlay;
    private TextClock clockView;
    private TextView hintText;
    private EditText searchBar;

    private int currentTextColor = Color.WHITE;
    private int currentAccentColor = Color.WHITE;
    private static final String WALLPAPER_FILE = "custom_wallpaper.jpg";

    static class AppDetail {
        String label;
        String packageName;
    }

    private final ActivityResultLauncher<String> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    saveAndApplyWallpaper(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_main);

            wallpaperView = findViewById(R.id.wallpaperView);
            scrimOverlay = findViewById(R.id.scrimOverlay);
            clockView = findViewById(R.id.clockView);
            hintText = findViewById(R.id.hintText);
            searchBar = findViewById(R.id.searchBar);
            ListView appListView = findViewById(R.id.appListView);
            FrameLayout rootLayout = findViewById(R.id.rootLayout);

            packageManager = getPackageManager();
            loadApps();

            appNames = new ArrayList<>();
            filteredApps = new ArrayList<>(allApps);
            for (AppDetail app : filteredApps) {
                appNames.add(app.label);
            }

            adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, appNames) {
                @NonNull
                @Override
                public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                    TextView textView = (TextView) super.getView(position, convertView, parent);
                    textView.setTextColor(currentTextColor);
                    textView.setTextSize(18f);
                    return textView;
                }
            };
            appListView.setAdapter(adapter);

            loadSavedWallpaper();

            View.OnLongClickListener wallpaperTrigger = v -> {
                pickImageLauncher.launch("image/*");
                return true;
            };
            rootLayout.setOnLongClickListener(wallpaperTrigger);
            appListView.setOnItemLongClickListener((parent, view, position, id) -> {
                pickImageLauncher.launch("image/*");
                return true;
            });

            appListView.setOnItemClickListener((parent, view, position, id) -> {
                Intent launchIntent = packageManager.getLaunchIntentForPackage(filteredApps.get(position).packageName);
                if (launchIntent != null) {
                    startActivity(launchIntent);
                }
            });

            searchBar.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    filterApps(s.toString());
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        } catch (Exception e) {
            TextView errorView = new TextView(this);
            errorView.setText("Error: " + e.toString());
            errorView.setTextColor(Color.RED);
            errorView.setPadding(40, 80, 40, 40);
            setContentView(errorView);
        }
    }

    private void saveAndApplyWallpaper(Uri uri) {
        try {
            InputStream inputStream = getContentResolver().openInputStream(uri);
            Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
            if (inputStream != null) inputStream.close();

            if (bitmap != null) {
                File file = new File(getFilesDir(), WALLPAPER_FILE);
                FileOutputStream out = new FileOutputStream(file);
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out);
                out.flush();
                out.close();

                applyBitmapAndTheme(bitmap);
                Toast.makeText(this, "Wallpaper & Adaptive Theme Applied", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadSavedWallpaper() {
        File file = new File(getFilesDir(), WALLPAPER_FILE);
        if (file.exists()) {
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (bitmap != null) {
                applyBitmapAndTheme(bitmap);
            }
        }
    }

    private void applyBitmapAndTheme(Bitmap bitmap) {
        wallpaperView.setImageBitmap(bitmap);

        Palette.from(bitmap).generate(palette -> {
            if (palette == null) return;

            int dominantColor = palette.getDominantColor(Color.BLACK);
            double luminance = ColorUtils.calculateLuminance(dominantColor);
            boolean isLightWallpaper = luminance > 0.5;

            if (isLightWallpaper) {
                currentTextColor = Color.parseColor("#111111");
                scrimOverlay.setBackgroundColor(Color.parseColor("#88FFFFFF"));
                currentAccentColor = palette.getDarkVibrantColor(Color.parseColor("#222222"));
            } else {
                currentTextColor = Color.parseColor("#FFFFFF");
                scrimOverlay.setBackgroundColor(Color.parseColor("#66000000"));
                currentAccentColor = palette.getLightVibrantColor(Color.parseColor("#BB86FC"));
            }

            clockView.setTextColor(currentAccentColor);
            hintText.setTextColor(ColorUtils.setAlphaComponent(currentTextColor, 170));
            searchBar.setTextColor(currentTextColor);
            searchBar.setHintTextColor(ColorUtils.setAlphaComponent(currentTextColor, 150));
            searchBar.setBackgroundTintList(ColorStateList.valueOf(currentAccentColor));

            adapter.notifyDataSetChanged();
        });
    }

    private void loadApps() {
        allApps = new ArrayList<>();
        Intent intent = new Intent(Intent.ACTION_MAIN, null);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);

        List<ResolveInfo> availableActivities = packageManager.queryIntentActivities(intent, 0);
        for (ResolveInfo ri : availableActivities) {
            AppDetail app = new AppDetail();
            app.label = ri.loadLabel(packageManager).toString();
            app.packageName = ri.activityInfo.packageName;
            allApps.add(app);
        }
        Collections.sort(allApps, (a, b) -> a.label.compareToIgnoreCase(b.label));
    }

    private void filterApps(String query) {
        filteredApps.clear();
        appNames.clear();
        for (AppDetail app : allApps) {
            if (app.label.toLowerCase().contains(query.toLowerCase())) {
                filteredApps.add(app);
                appNames.add(app.label);
            }
        }
        adapter.notifyDataSetChanged();
    }

    @Override
    public void onBackPressed() {
        // Stay on home screen
    }
}
