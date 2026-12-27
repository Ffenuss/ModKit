package io.github.ffenuss.modkit.spacecompanion;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Local display metadata only. Opening a game always requires a fresh byte verification. */
final class AnalysisGame {
    final SpaceAnalysisReader.Profile profile;
    final String label, problem;

    private AnalysisGame(SpaceAnalysisReader.Profile profile, String label, String problem) {
        this.profile = profile;
        this.label = label;
        this.problem = problem;
    }

    @SuppressWarnings("deprecation")
    static AnalysisGame describe(Context context, SpaceAnalysisReader.Profile profile) {
        String name = profile.pkg;
        try {
            PackageManager pm = context.getPackageManager();
            PackageInfo current = SpaceCatalogReader.packageInfo(pm, profile.pkg);
            ApplicationInfo app = current.applicationInfo;
            if (app == null) throw new PackageManager.NameNotFoundException();
            String title = pm.getApplicationLabel(app).toString().replace('\n', ' ').trim();
            if (!title.isEmpty()) name = title.substring(0, Math.min(96, title.length()));
            long code = Build.VERSION.SDK_INT >= 28 ? current.getLongVersionCode() : current.versionCode;
            String problem = null;
            if (profile.version != code) problem = "Версия изменилась. Повторите анализ в ModKit.";
            else if (profile.count != 1 + (app.splitSourceDirs == null ? 0 : app.splitSourceDirs.length))
                problem = "Состав APK изменился. Обновите профиль в ModKit.";
            else if (!app.enabled || pm.getLaunchIntentForPackage(profile.pkg) == null)
                problem = "Экран запуска недоступен.";
            return new AnalysisGame(profile, name, problem);
        } catch (PackageManager.NameNotFoundException | RuntimeException missing) {
            return new AnalysisGame(profile, name, "Игра не установлена или недоступна.");
        }
    }

    String key() {
        return profile.publisher + "/" + profile.pkg + "/" + profile.hash;
    }

    static AlertDialog choose(Activity activity, List<AnalysisGame> games, Consumer<AnalysisGame> accept) {
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int inset = (int) (16 * activity.getResources().getDisplayMetrics().density);
        panel.setPadding(inset, 0, inset, inset);
        EditText search = new EditText(activity);
        search.setSingleLine(true);
        search.setHint("Название или пакет игры");
        panel.addView(search);
        TextView empty = new TextView(activity);
        empty.setText("Совпадений нет");
        panel.addView(empty);
        ListView list = new ListView(activity);
        panel.addView(list, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        list.setEmptyView(empty);
        ArrayAdapter<AnalysisGame> adapter = new ArrayAdapter<AnalysisGame>(activity,
                android.R.layout.simple_list_item_2, android.R.id.text1, new ArrayList<>(games)) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                View row = super.getView(position, recycled, parent);
                AnalysisGame game = getItem(position);
                TextView name = row.findViewById(android.R.id.text1);
                TextView detail = row.findViewById(android.R.id.text2);
                name.setText(game.label);
                detail.setText(game.profile.pkg);
                if (game.problem != null) name.setText(game.label + " · нужна проверка");
                return row;
            }
        };
        list.setAdapter(adapter);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                String query = s.toString().trim().toLowerCase(Locale.ROOT);
                adapter.setNotifyOnChange(false);
                adapter.clear();
                for (AnalysisGame item : games) {
                    if (item.label.toLowerCase(Locale.ROOT).contains(query) ||
                        item.profile.pkg.toLowerCase(Locale.ROOT).contains(query)) adapter.add(item);
                }
                adapter.notifyDataSetChanged();
            }
        });
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Мои игры")
            .setView(panel).setNegativeButton("Отмена", null).create();
        list.setOnItemClickListener((parent, view, position, id) -> {
            AnalysisGame selected = adapter.getItem(position);
            dialog.dismiss();
            if (selected != null) accept.accept(selected);
        });
        dialog.show();
        return dialog;
    }
}
