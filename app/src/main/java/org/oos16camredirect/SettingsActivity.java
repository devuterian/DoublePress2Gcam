package org.oos16camredirect;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SettingsActivity extends Activity {
    private static final String ACTION_SECURE = "android.media.action.STILL_IMAGE_CAMERA_SECURE";
    private static final String ACTION_NORMAL = "android.media.action.STILL_IMAGE_CAMERA";

    private static final int COLOR_PRIMARY = 0xFF6750A4;
    private static final int COLOR_ON_PRIMARY = 0xFFFFFFFF;
    private static final int COLOR_PRIMARY_CONTAINER = 0xFFEADDFF;
    private static final int COLOR_ON_PRIMARY_CONTAINER = 0xFF21005D;
    private static final int COLOR_SURFACE = 0xFFFFFBFE;
    private static final int COLOR_SURFACE_CONTAINER = 0xFFF3EDF7;
    private static final int COLOR_SURFACE_CONTAINER_HIGH = 0xFFECE6F0;
    private static final int COLOR_ON_SURFACE = 0xFF1D1B20;
    private static final int COLOR_ON_SURFACE_VARIANT = 0xFF49454F;
    private static final int COLOR_OUTLINE_VARIANT = 0xFFCAC4D0;

    private final List<ChoiceRow> choiceRows = new ArrayList<>();
    private LinearLayout listContainer;
    private TextView statusView;
    private List<CameraChoice> choices = new ArrayList<>();
    private CameraChoice selectedChoice;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(COLOR_SURFACE);
        getWindow().setNavigationBarColor(COLOR_SURFACE);
        buildContent();
        scanAndRenderChoices();
    }

    private void buildContent() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(COLOR_SURFACE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(24), dp(24), dp(24));
        scrollView.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView eyebrow = text("Xposed module setup", 13, COLOR_PRIMARY, Typeface.BOLD);
        root.addView(eyebrow);

        TextView title = text("GCam Power Tap", 32, COLOR_ON_SURFACE, Typeface.BOLD);
        title.setPadding(0, dp(6), 0, 0);
        root.addView(title);

        TextView subtitle = text(
                "Pick the GCam app that should open when the double-power camera shortcut fires.",
                16,
                COLOR_ON_SURFACE_VARIANT,
                Typeface.NORMAL);
        subtitle.setLineSpacing(dp(2), 1.0f);
        subtitle.setPadding(0, dp(8), 0, dp(20));
        root.addView(subtitle);

        statusView = text("", 15, COLOR_ON_PRIMARY_CONTAINER, Typeface.NORMAL);
        statusView.setPadding(dp(18), dp(16), dp(18), dp(16));
        statusView.setBackground(rounded(COLOR_PRIMARY_CONTAINER, 24, 0));
        root.addView(statusView, matchWrap());

        TextView sectionTitle = text("Installed GCam candidates", 20, COLOR_ON_SURFACE, Typeface.BOLD);
        sectionTitle.setPadding(0, dp(28), 0, dp(12));
        root.addView(sectionTitle);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer, matchWrap());

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        actions.setPadding(0, dp(24), 0, 0);
        actions.setBaselineAligned(false);
        root.addView(actions, matchWrap());

        Button rescanButton = outlinedButton("Rescan");
        rescanButton.setOnClickListener(v -> scanAndRenderChoices());
        actions.addView(rescanButton, new LinearLayout.LayoutParams(0, dp(48), 1f));

        View actionGap = new View(this);
        actions.addView(actionGap, new LinearLayout.LayoutParams(dp(12), 1));

        Button saveButton = filledButton("Save choice");
        saveButton.setOnClickListener(v -> saveSelectedChoice());
        actions.addView(saveButton, new LinearLayout.LayoutParams(0, dp(48), 1f));

        Button autoButton = textButton("Use auto-detect");
        autoButton.setOnClickListener(v -> clearSavedChoice());
        LinearLayout.LayoutParams autoParams = matchWrap();
        autoParams.topMargin = dp(12);
        root.addView(autoButton, autoParams);

        setContentView(scrollView);
    }

    private void scanAndRenderChoices() {
        choices = findGCamChoices();
        SharedPreferences preferences =
                getSharedPreferences(GCamTargetRegistry.PREFS_NAME, MODE_PRIVATE);
        String savedPackage =
                preferences.getString(GCamTargetRegistry.PREF_TARGET_PACKAGE, null);

        selectedChoice = null;
        for (CameraChoice choice : choices) {
            if (choice.packageName.equals(savedPackage)) {
                selectedChoice = choice;
                break;
            }
        }
        if (selectedChoice == null && !choices.isEmpty()) {
            selectedChoice = choices.get(0);
        }

        renderChoices(savedPackage);
    }

    private void renderChoices(String savedPackage) {
        choiceRows.clear();
        listContainer.removeAllViews();

        if (choices.isEmpty()) {
            statusView.setText("No GCam candidates found. Install a GCam port, then rescan.");
            TextView empty = text(
                    "The module will keep falling back to automatic detection when the shortcut runs.",
                    15,
                    COLOR_ON_SURFACE_VARIANT,
                    Typeface.NORMAL);
            empty.setPadding(dp(18), dp(18), dp(18), dp(18));
            empty.setBackground(rounded(COLOR_SURFACE_CONTAINER, 18, 0));
            listContainer.addView(empty, matchWrap());
            return;
        }

        CameraChoice recommended = choices.get(0);
        if (savedPackage != null && selectedChoice != null) {
            statusView.setText("Current choice: " + selectedChoice.label
                    + "\n" + selectedChoice.packageName);
        } else {
            statusView.setText("Recommended: " + recommended.label
                    + "\nYou can save it or choose another installed GCam.");
        }

        for (int i = 0; i < choices.size(); i++) {
            CameraChoice choice = choices.get(i);
            ChoiceRow row = addChoiceRow(choice, i == 0);
            choiceRows.add(row);
        }
        updateSelectedRows();
    }

    private ChoiceRow addChoiceRow(CameraChoice choice, boolean recommended) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        row.setMinimumHeight(dp(72));
        row.setBackground(rounded(COLOR_SURFACE_CONTAINER, 20, 1));

        RadioButton radioButton = new RadioButton(this);
        radioButton.setClickable(false);
        row.addView(radioButton, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout textColumn = new LinearLayout(this);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        row.addView(textColumn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView label = text(choice.label, 16, COLOR_ON_SURFACE, Typeface.BOLD);
        textColumn.addView(label);

        String summary = choice.packageName + "\n"
                + summarizeActivity("Secure", choice.secureActivity) + "  "
                + summarizeActivity("Normal", choice.normalActivity);
        TextView detail = text(summary, 13, COLOR_ON_SURFACE_VARIANT, Typeface.NORMAL);
        detail.setPadding(0, dp(4), 0, 0);
        textColumn.addView(detail);

        if (recommended) {
            TextView badge = text("Recommended", 12, COLOR_ON_PRIMARY, Typeface.BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(dp(10), dp(4), dp(10), dp(4));
            badge.setBackground(rounded(COLOR_PRIMARY, 999, 0));
            textColumn.addView(badge, wrapWithTopMargin(dp(8)));
        }

        row.setOnClickListener(v -> {
            selectedChoice = choice;
            updateSelectedRows();
        });

        LinearLayout.LayoutParams params = matchWrap();
        params.bottomMargin = dp(10);
        listContainer.addView(row, params);
        return new ChoiceRow(row, radioButton, choice);
    }

    private void updateSelectedRows() {
        for (ChoiceRow row : choiceRows) {
            boolean selected = row.choice == selectedChoice;
            row.radioButton.setChecked(selected);
            row.container.setBackground(rounded(
                    selected ? COLOR_SURFACE_CONTAINER_HIGH : COLOR_SURFACE_CONTAINER,
                    20,
                    selected ? 2 : 1));
        }
    }

    private void saveSelectedChoice() {
        if (selectedChoice == null) {
            Toast.makeText(this, "No GCam candidate selected.", Toast.LENGTH_SHORT).show();
            return;
        }

        boolean committed = getSharedPreferences(GCamTargetRegistry.PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(GCamTargetRegistry.PREF_TARGET_PACKAGE, selectedChoice.packageName)
                .putLong(GCamTargetRegistry.PREF_UPDATED_AT, System.currentTimeMillis())
                .commit();
        makePreferencesReadable();

        if (committed) {
            statusView.setText("Saved: " + selectedChoice.label
                    + "\nThe shortcut will use this GCam before auto-detect fallback.");
            Toast.makeText(this, "GCam choice saved.", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Could not save GCam choice.", Toast.LENGTH_SHORT).show();
        }
    }

    private void clearSavedChoice() {
        boolean committed = getSharedPreferences(GCamTargetRegistry.PREFS_NAME, MODE_PRIVATE)
                .edit()
                .clear()
                .putLong(GCamTargetRegistry.PREF_UPDATED_AT, System.currentTimeMillis())
                .commit();
        makePreferencesReadable();

        if (committed) {
            Toast.makeText(this, "Auto-detect enabled.", Toast.LENGTH_SHORT).show();
            scanAndRenderChoices();
        } else {
            Toast.makeText(this, "Could not update settings.", Toast.LENGTH_SHORT).show();
        }
    }

    private List<CameraChoice> findGCamChoices() {
        PackageManager packageManager = getPackageManager();
        LinkedHashMap<String, CameraChoice> found = new LinkedHashMap<>();

        for (String packageName : GCamTargetRegistry.TARGET_PACKAGE_CANDIDATES) {
            CameraChoice choice = resolveChoiceForPackage(packageManager, packageName);
            if (choice != null) {
                found.put(packageName, choice);
            }
        }

        addInstalledHandlers(packageManager, found, ACTION_SECURE);
        addInstalledHandlers(packageManager, found, ACTION_NORMAL);

        return new ArrayList<>(found.values());
    }

    private CameraChoice resolveChoiceForPackage(PackageManager packageManager, String packageName) {
        String secureActivity = resolveActivityForPackage(packageManager, packageName, ACTION_SECURE);
        String normalActivity = resolveActivityForPackage(packageManager, packageName, ACTION_NORMAL);
        if (secureActivity == null && normalActivity == null) {
            return null;
        }
        return new CameraChoice(
                packageName,
                loadAppLabel(packageManager, packageName),
                secureActivity,
                normalActivity);
    }

    private void addInstalledHandlers(
            PackageManager packageManager,
            Map<String, CameraChoice> found,
            String action) {
        List<ResolveInfo> activities = packageManager.queryIntentActivities(new Intent(action), 0);
        if (activities == null) {
            return;
        }
        for (ResolveInfo resolveInfo : activities) {
            ActivityInfo activityInfo = resolveInfo != null ? resolveInfo.activityInfo : null;
            if (activityInfo == null
                    || activityInfo.packageName == null
                    || activityInfo.name == null) {
                continue;
            }
            if (GCamTargetRegistry.OPLUS_CAMERA_PACKAGE.equals(activityInfo.packageName)) {
                continue;
            }
            String label = loadActivityLabel(packageManager, activityInfo);
            if (!GCamTargetRegistry.looksLikeGCamTarget(activityInfo.packageName, label)) {
                continue;
            }

            CameraChoice existing = found.get(activityInfo.packageName);
            if (existing == null) {
                existing = new CameraChoice(activityInfo.packageName, label, null, null);
                found.put(activityInfo.packageName, existing);
            }
            if (ACTION_SECURE.equals(action) && existing.secureActivity == null) {
                existing.secureActivity = activityInfo.name;
            } else if (ACTION_NORMAL.equals(action) && existing.normalActivity == null) {
                existing.normalActivity = activityInfo.name;
            }
        }
    }

    private String loadActivityLabel(PackageManager packageManager, ActivityInfo activityInfo) {
        try {
            CharSequence label = activityInfo.loadLabel(packageManager);
            if (label != null) {
                return label.toString();
            }
        } catch (Throwable ignored) {
        }
        try {
            CharSequence label = activityInfo.applicationInfo.loadLabel(packageManager);
            if (label != null) {
                return label.toString();
            }
        } catch (Throwable ignored) {
        }
        return activityInfo.packageName;
    }

    private String resolveActivityForPackage(
            PackageManager packageManager,
            String packageName,
            String action) {
        Intent intent = new Intent(action);
        intent.setPackage(packageName);
        List<ResolveInfo> activities = packageManager.queryIntentActivities(intent, 0);
        if (activities == null) {
            return null;
        }
        for (ResolveInfo resolveInfo : activities) {
            ActivityInfo activityInfo = resolveInfo != null ? resolveInfo.activityInfo : null;
            if (activityInfo != null && packageName.equals(activityInfo.packageName)) {
                return activityInfo.name;
            }
        }
        return null;
    }

    private String loadAppLabel(PackageManager packageManager, String packageName) {
        try {
            ApplicationInfo info = packageManager.getApplicationInfo(packageName, 0);
            CharSequence label = packageManager.getApplicationLabel(info);
            if (label != null) {
                return label.toString();
            }
        } catch (Throwable ignored) {
        }
        return packageName;
    }

    private void makePreferencesReadable() {
        try {
            File prefsFile = new File(getApplicationInfo().dataDir,
                    "shared_prefs/" + GCamTargetRegistry.PREFS_NAME + ".xml");
            File prefsDir = prefsFile.getParentFile();
            if (prefsDir != null) {
                prefsDir.setExecutable(true, false);
                prefsDir.setReadable(true, false);
            }
            prefsFile.setReadable(true, false);
        } catch (Throwable ignored) {
        }
    }

    private String summarizeActivity(String label, String activityName) {
        if (activityName == null || activityName.isEmpty()) {
            return label + ": fallback";
        }
        int lastDot = activityName.lastIndexOf('.');
        String shortName = lastDot >= 0 ? activityName.substring(lastDot + 1) : activityName;
        return String.format(Locale.US, "%s: %s", label, shortName);
    }

    private TextView text(String value, int sp, int color, int style) {
        TextView textView = new TextView(this);
        textView.setText(value);
        textView.setTextSize(sp);
        textView.setTextColor(color);
        textView.setTypeface(Typeface.DEFAULT, style);
        return textView;
    }

    private Button filledButton(String label) {
        Button button = baseButton(label);
        button.setTextColor(COLOR_ON_PRIMARY);
        button.setBackground(rounded(COLOR_PRIMARY, 999, 0));
        return button;
    }

    private Button outlinedButton(String label) {
        Button button = baseButton(label);
        button.setTextColor(COLOR_PRIMARY);
        button.setBackground(rounded(COLOR_SURFACE, 999, 1));
        return button;
    }

    private Button textButton(String label) {
        Button button = baseButton(label);
        button.setTextColor(COLOR_PRIMARY);
        button.setBackgroundColor(0x00000000);
        return button;
    }

    private Button baseButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setMinHeight(dp(48));
        button.setPadding(dp(12), 0, dp(12), 0);
        return button;
    }

    private GradientDrawable rounded(int color, int radiusDp, int strokeDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) {
            drawable.setStroke(dp(strokeDp), COLOR_OUTLINE_VARIANT);
        }
        return drawable;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams wrapWithTopMargin(int topMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = topMargin;
        return params;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private static final class CameraChoice {
        final String packageName;
        final String label;
        String secureActivity;
        String normalActivity;

        CameraChoice(
                String packageName,
                String label,
                String secureActivity,
                String normalActivity) {
            this.packageName = packageName;
            this.label = label;
            this.secureActivity = secureActivity;
            this.normalActivity = normalActivity;
        }
    }

    private static final class ChoiceRow {
        final View container;
        final RadioButton radioButton;
        final CameraChoice choice;

        ChoiceRow(View container, RadioButton radioButton, CameraChoice choice) {
            this.container = container;
            this.radioButton = radioButton;
            this.choice = choice;
        }
    }
}
