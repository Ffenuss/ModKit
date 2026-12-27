package io.github.ffenuss.modkit.spacecompanion;

import android.app.Activity;
import dev.modkit.practice.PracticeSpec;
import android.app.AlertDialog;
import java.util.ArrayList;
import java.util.List;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.content.Intent;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Minimal buildable cross-app host. This is an authenticated profile viewer and
 * ordinary Android launcher, NOT a guest virtualization engine or live overlay.
 */
public final class SpaceCompanionActivity extends Activity {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final AtomicInteger generation = new AtomicInteger();
    private TextView status;
    private LinearLayout analysisPanel;
    private LinearLayout builds;
    private Button showBuilds;
    private boolean expanded;
    private int inset;
    private AlertDialog chooser;
    private int analysisTicket;
    private SharedPreferences library;
    private Button start;
    private TextView catalogStatus;
    private LinearLayout catalogRows;
    private ContentObserver updates;
    private SpaceProfileReader.Result current;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        library = getSharedPreferences("space-library", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        inset = padding;
        expanded = state != null && state.getBoolean("expandedBuilds");
        root.setPadding(padding, padding, padding, padding);
        TextView title = new TextView(this);
        title.setTextSize(24);
        title.setText("Space Companion");
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(0, 0, 0, padding);
        root.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        analysisPanel = new LinearLayout(this);
        analysisPanel.setOrientation(LinearLayout.VERTICAL);
        root.addView(analysisPanel);
        showBuilds = new Button(this);
        showBuilds.setAllCaps(false);
        showBuilds.setOnClickListener(v -> {
            expanded = !expanded;
            displayBuilds(true);
        });
        root.addView(showBuilds);
        builds = new LinearLayout(this);
        builds.setOrientation(LinearLayout.VERTICAL);
        root.addView(builds);
        displayBuilds(false);
        TextView explanation = new TextView(this);
        explanation.setTextSize(16);
        explanation.setText("Сборки ModKit проверяются отдельно. Игры открываются через Android без виртуальной машины.");
        builds.addView(explanation);
        status = new TextView(this);
        status.setTextSize(17);
        status.setPadding(0, padding, 0, padding);
        builds.addView(status);
        Button refresh = new Button(this);
        refresh.setText("Проверить профиль");
        refresh.setOnClickListener(v -> refresh());
        refresh.setAllCaps(false);
        builds.addView(refresh);
        start = new Button(this);
        start.setText("Запустить проверенную установленную игру");
        start.setEnabled(false);
        start.setOnClickListener(v -> launchVerified());
        start.setAllCaps(false);
        builds.addView(start);
        TextView gamesTitle = new TextView(this);
        gamesTitle.setTextSize(20);
        gamesTitle.setPadding(0, padding, 0, padding / 2);
        gamesTitle.setText("Сборки игр · отдельные профили");
        builds.addView(gamesTitle);
        catalogStatus = new TextView(this);
        builds.addView(catalogStatus);
        catalogRows = new LinearLayout(this);
        catalogRows.setOrientation(LinearLayout.VERTICAL);
        builds.addView(catalogRows);
        ScrollView scroll = new ScrollView(this);
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            scroll.setOnApplyWindowInsetsListener((view, window) -> {
                android.graphics.Insets bars = window.getInsets(
                    android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return window;
            });
        }
        scroll.addView(root);
        setContentView(scroll);
        PracticeActivity.lightSystemBars(this);

        updates = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override public void onChange(boolean selfChange, Uri uri) {
                refresh();
            }
        };
        for (String publisher : new String[]{
                "io.github.ffenuss.modkit.test", "io.github.ffenuss.modkit"}) {
            // Android 10 may throw SecurityException when observing a missing
            // authority. Never crash just because release ModKit is absent
            // while a valid debug ModKit is installed (or vice versa).
            if (getPackageManager().checkSignatures(getPackageName(), publisher) !=
                    android.content.pm.PackageManager.SIGNATURE_MATCH) continue;
            try {
                getContentResolver().registerContentObserver(
                        Uri.parse("content://" + publisher + ".space-menu"),
                        true, updates);
            } catch (SecurityException | IllegalArgumentException unavailable) {
                // onResume still performs a fresh authenticated read.
            }
        }
    }

    private void displayBuilds(boolean hasGames) {
        showBuilds.setVisibility(hasGames ? android.view.View.VISIBLE : android.view.View.GONE);
        builds.setVisibility(!hasGames || expanded ? android.view.View.VISIBLE : android.view.View.GONE);
        showBuilds.setText(expanded ? "Скрыть сборки ModKit" : "Показать сборки ModKit");
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("expandedBuilds", expanded);
        super.onSaveInstanceState(state);
    }

    @Override public void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        final int version = generation.incrementAndGet();
        current = null;
        start.setEnabled(false);
        status.setText("Проверка профиля и файлов APK...");
        catalogStatus.setText("Загрузка списка сборок...");
        catalogRows.removeAllViews();
        analysisTicket++;
        if (chooser != null) chooser.dismiss();
        analysisPanel.removeAllViews();
        io.execute(() -> {
            SpaceAnalysisReader.Catalog analysis = SpaceAnalysisReader.catalog(this);
            List<AnalysisGame> games = new ArrayList<>();
            for (SpaceAnalysisReader.Profile item : analysis.profiles) {
                if (version != generation.get()) return;
                games.add(AnalysisGame.describe(this, item));
            }
            runOnUiThread(() -> {
                if (isDestroyed() || generation.get() != version) return;
                renderLibrary(games, analysis.error, analysis.focusId);
            });
            SpaceProfileReader.Result result = SpaceProfileReader.load(this);
            SpaceCatalogReader.Catalog catalog = SpaceCatalogReader.load(this);
            runOnUiThread(() -> {
                if (isDestroyed() || generation.get() != version) return;
                current = result.ready ? result : null;
                status.setText(result.message);
                start.setEnabled(result.ready);
                catalogStatus.setText(catalog.message);
                // Catalog entries are *not* pre-verified. Each button re-reads
                // the signed publisher and hashes its own game on every tap.
                for (SpaceCatalogReader.Entry entry : catalog.entries) {
                    Button game = new Button(this);
                    game.setText("Проверить и запустить: " + entry.packageName);
                    game.setAllCaps(false);
                    game.setOnClickListener(v -> launchCatalogEntry(entry, false));
                    catalogRows.addView(game);
                    Button overlay = new Button(this);
                    overlay.setText("Оверлей и запуск: " + entry.packageName);
                    overlay.setAllCaps(false);
                    overlay.setOnClickListener(v -> launchCatalogEntry(entry, true));
                    catalogRows.addView(overlay);
                }
            });
        });
    }

    private void renderLibrary(List<AnalysisGame> games, String error, String focusId) {
        displayBuilds(!games.isEmpty());
        if (games.isEmpty()) {
            if (error == null) library.edit().clear().apply();
            if (error != null) {
                TextView warning = new TextView(this);
                warning.setText(error);
                analysisPanel.addView(warning);
            }
            return;
        }
        AnalysisGame primary = games.get(0);
        AnalysisGame selected = primary;
        String focus = focusId.isEmpty() ? primary.key() : primary.profile.publisher + "/" + focusId;
        if (focus.equals(library.getString("focus", null))) {
            String remembered = library.getString("active", null);
            for (AnalysisGame item : games) if (item.key().equals(remembered)) selected = item;
        }
        library.edit().putString("focus", focus).putString("active", selected.key()).apply();
        renderAnalysis(games, selected);
    }

    private static String startSummary(PracticeSpec spec, int mask) {
        if (spec == PracticeSpec.POLAR && mask == 1) return "турбо";
        switch (mask) {
            case PracticeSession.BOTH: return "шаг ×2 и щит";
            case PracticeSession.DOUBLE_STEP: return "шаг ×2";
            case PracticeSession.SHIELD: return "щит";
            default: return "без эффектов";
        }
    }

    private void renderAnalysis(List<AnalysisGame> games, AnalysisGame game) {
        final SpaceAnalysisReader.Profile profile = game.profile;
        final int ticket = ++analysisTicket;
        analysisPanel.removeAllViews();
        if (games.size() > 1) {
            Button change = new Button(this);
            change.setAllCaps(false);
            change.setText("Выбрать игру · " + games.size());
            change.setOnClickListener(v -> chooser = AnalysisGame.choose(this, games, next -> {
                if (ticket == analysisTicket && !isDestroyed()) {
                    library.edit().putString("active", next.key()).apply();
                    renderAnalysis(games, next);
                }
            }));
            analysisPanel.addView(change);
        }
        TextView label = new TextView(this);
        label.setPadding(0, inset / 2, 0, inset / 4);
        label.setText(game.label);
        label.setTextSize(21);
        label.setTypeface(null, android.graphics.Typeface.BOLD);
        analysisPanel.addView(label);
        TextView heading = new TextView(this);
        heading.setTextSize(14);
        heading.setText("Профиль анализа · " + profile.pkg);
        analysisPanel.addView(heading);
        TextView info = new TextView(this);
        info.setPadding(0, inset / 2, 0, inset / 2);
        info.setText("Версия " + profile.version + " · APK: " + profile.count +
                " · кандидатов: " + profile.candidates + (profile.partial ? " · неполный анализ" : "") +
                "\n" + profile.engines + "\nSHA-256 · " + profile.hash.substring(0, 12));
        analysisPanel.addView(info);
        Button run = new Button(this);
        run.setAllCaps(false);
        run.setText("Сверить и запустить оригинал");
        analysisPanel.addView(run);
        TextView note = new TextView(this);
        note.setPadding(0, inset / 4, 0, inset);
        note.setText(game.problem == null ? "Обычный запуск Android без применения модификаций." : game.problem);
        run.setEnabled(game.problem == null);
        analysisPanel.addView(note);
        if (profile.practice && game.problem == null) {
            Button practice = new Button(this);
            practice.setAllCaps(false);
            practice.setText("Тренировка · " + startSummary(profile.spec, profile.initial));
            practice.setOnClickListener(v -> {
                if (ticket != analysisTicket) return;
                if (!profile.spec.editable) {
                    PracticeActivity.open(this, profile, profile.initial);
                    return;
                }
                String[] labels = profile.spec.labels();
                boolean[] enabled = new boolean[labels.length];
                for (int i = 0; i < enabled.length; i++) enabled[i] = (profile.initial & (1 << i)) != 0;
                chooser = new AlertDialog.Builder(this)
                    .setTitle("Эффекты на один запуск")
                    .setMultiChoiceItems(labels, enabled,
                        (dialog, index, checked) -> enabled[index] = checked)
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Начать", (dialog, which) -> {
                        if (ticket != analysisTicket || isDestroyed() || isFinishing()) return;
                        int mask = 0;
                        for (int i = 0; i < enabled.length; i++) if (enabled[i]) mask |= 1 << i;
                        PracticeActivity.open(this, profile, mask);
                    }).show();
            });
            analysisPanel.addView(practice);
        }
        run.setOnClickListener(v -> {
            final int version = generation.get();
            run.setEnabled(false);
            note.setText("Проверяем профиль и все файлы игры…");
            io.execute(() -> {
                boolean ready = SpaceAnalysisReader.verifies(this, profile);
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing() || generation.get() != version || ticket != analysisTicket) return;
                    run.setEnabled(true);
                    if (!hasWindowFocus()) {
                        note.setText("Вернитесь в Companion и повторите проверку.");
                        return;
                    }
                    Intent intent = getPackageManager().getLaunchIntentForPackage(profile.pkg);
                    if (!ready || intent == null || intent.getComponent() == null ||
                            !profile.pkg.equals(intent.getComponent().getPackageName())) {
                        note.setText("Профиль отозван, игра недоступна или её файлы изменились.");
                        return;
                    }
                    try {
                        note.setText("Файлы игры совпадают.");
                        startActivity(new Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (RuntimeException unavailable) {
                        note.setText("Не удалось открыть оригинал. Обновите профиль.");
                    }
                });
            });
        });
    }

    private void launchCatalogEntry(
            SpaceCatalogReader.Entry selected, boolean withOverlay) {
        if (selected == null) return;
        if (withOverlay && !Settings.canDrawOverlays(this)) {
            status.setText("Разрешите показывать окно поверх других приложений. " +
                    "После возврата нажмите кнопку запуска ещё раз.");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (RuntimeException unavailable) {
                status.setText("Настройка разрешения оверлея недоступна.");
            }
            return;
        }
        final int version = generation.incrementAndGet();
        start.setEnabled(false);
        status.setText("Проверка подписи и APK: " + selected.packageName);
        io.execute(() -> {
            SpaceCatalogReader.Verification verification =
                    SpaceCatalogReader.verify(this, selected);
            // For an instrumented, preconfigured game, instantiate its own
            // Runtime Probe provider BEFORE bringing its Activity forward.
            // This registers lifecycle callbacks in time for the next resume.
            // An unprepared game is merely reported unavailable; it is never
            // patched or modified during this read-only prewarm.
            if (verification.ready && withOverlay &&
                    !RuntimeControlBridge.supports(selected)) {
                PreparedNativeRecipeBridge.read(this, selected);
            }
            runOnUiThread(() -> {
                if (isDestroyed() || generation.get() != version) return;
                if (!verification.ready) {
                    status.setText(verification.message);
                    return;
                }
                Intent intent = getPackageManager()
                        .getLaunchIntentForPackage(selected.packageName);
                if (intent == null || intent.getComponent() == null ||
                        !selected.packageName.equals(intent.getComponent().getPackageName())) {
                    status.setText("Экран запуска игры больше недоступен.");
                    return;
                }
                Intent serviceIntent = new Intent(this, SpaceOverlayService.class)
                        .setAction(SpaceOverlayService.ACTION_START)
                        .putExtra(SpaceOverlayService.EXTRA_PACKAGE, selected.packageName)
                        .putExtra(SpaceOverlayService.EXTRA_ARTIFACT, selected.artifactSha256)
                        .putExtra(SpaceOverlayService.EXTRA_PUBLISHER, selected.publisher);
                try {
                    if (withOverlay) startForegroundService(serviceIntent);
                    startActivity(new Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException failure) {
                    if (withOverlay) stopService(serviceIntent);
                    status.setText("Не удалось открыть проверенную игру или меню.");
                } finally {
                    refresh();
                }
            });
        });
    }

    private void launchVerified() {
        final SpaceProfileReader.Result selected = current;
        if (selected == null || !selected.ready) return;
        start.setEnabled(false);
        final int version = generation.incrementAndGet();
        io.execute(() -> {
            // A stale/cached UI selection cannot authorize launch. Re-read the
            // publisher's index and rehash every installed APK on each click.
            SpaceProfileReader.Result verified = SpaceProfileReader.load(this);
            runOnUiThread(() -> {
                if (isDestroyed() || generation.get() != version) return;
                if (!selected.sameIdentity(verified)) {
                    current = null;
                    status.setText("Сборка изменилась. Повторите проверку.");
                    return;
                }
                Intent intent = getPackageManager().getLaunchIntentForPackage(selected.packageName);
                if (intent == null || intent.getComponent() == null ||
                        !selected.packageName.equals(intent.getComponent().getPackageName())) {
                    current = null;
                    status.setText("Экран запуска игры больше недоступен.");
                    return;
                }
                try {
                    startActivity(new Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (RuntimeException failure) {
                    status.setText("Не удалось запустить проверенную игру.");
                } finally {
                    refresh();
                }
            });
        });
    }

    @Override public void onDestroy() {
        generation.incrementAndGet();
        if (chooser != null) chooser.dismiss();
        getContentResolver().unregisterContentObserver(updates);
        io.shutdownNow();
        super.onDestroy();
    }
}
