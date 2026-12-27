package io.github.ffenuss.modkit.spacecompanion;

import android.app.Activity;
import dev.modkit.practice.PracticeSpec;
import dev.modkit.practice.PolarTrack;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.database.ContentObserver;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** UI only. State lives in the bound, isolated service shipped by our own test game. */
public final class PracticeActivity extends Activity {
    private static final String PERMISSION = PracticeSpec.PERMISSION;
    private static final int INK = 0xff172d39, TEAL = 0xff006956;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private PracticeSession session;
    private PracticeSpec spec;
    private PolarTrack track;
    private final Messenger replies = new Messenger(new Handler(Looper.getMainLooper(), this::receive));
    private final Runnable timeout = () -> end("Игра не ответила. Запустите тренировку заново.");
    private SpaceAnalysisReader.Profile profile;
    private int gameUid, padding, startMask;
    private boolean bound, observing, ended;
    private Messenger remote;
    private TextView status, counters, identity, reminder;
    private Button movement, shield, step, hit;

    static void open(Activity activity, SpaceAnalysisReader.Profile selected, int mask) {
        if (!selected.practice || !PracticeSession.allows(selected.preset, mask)) return;
        activity.startActivity(new Intent(activity, PracticeActivity.class)
            .putExtra("publisher", selected.publisher).putExtra("hash", selected.hash)
            .putExtra("pkg", selected.pkg).putExtra("version", selected.version)
            .putExtra("preset", selected.preset).putExtra("initial", selected.initial)
            .putExtra("count", selected.count).putExtra("mask", mask));
    }

    static void lightSystemBars(Activity activity) {
        if (Build.VERSION.SDK_INT >= 35) {
            WindowInsetsController c = activity.getWindow().getInsetsController();
            int icons = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS |
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (c != null) c.setSystemBarsAppearance(icons, icons);
        }
    }

    private final ContentObserver changes = new ContentObserver(main) {
        @Override public void onChange(boolean self, Uri uri) {
            if (ended) return;
            final String publisher = getIntent().getStringExtra("publisher");
            final String hash = getIntent().getStringExtra("hash");
            io.execute(() -> {
                if (find(publisher, hash) == null)
                    main.post(() -> end("Профиль изменён или недоступен. Тренировка завершена."));
            });
        }
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (ended) return;
            if (!name.equals(component(profile))) {
                end("Игра недоступна.");
                return;
            }
            remote = new Messenger(binder);
            command(PracticeSession.OPEN, startMask);
        }
        @Override public void onServiceDisconnected(ComponentName name) { end("Игра отключилась."); }
        @Override public void onBindingDied(ComponentName name) { end("Сборка игры изменилась."); }
        @Override public void onNullBinding(ComponentName name) { end("Игра отклонила запуск."); }
    };

    private static ComponentName component(SpaceAnalysisReader.Profile p) {
        return new ComponentName(p.pkg, p.pkg + ".IsolatedGameService");
    }

    private SpaceAnalysisReader.Profile find(String publisher, String hash) {
        for (SpaceAnalysisReader.Profile p : SpaceAnalysisReader.catalog(this).profiles)
            if (p.practice && p.publisher.equals(publisher) && p.hash.equals(hash) &&
                    p.pkg.equals(getIntent().getStringExtra("pkg")) &&
                    p.version == getIntent().getLongExtra("version", -1L) &&
                    p.preset.equals(getIntent().getStringExtra("preset")) &&
                    p.initial == getIntent().getIntExtra("initial", -1) &&
                    PracticeSession.allows(p.preset, startMask) &&
                    p.count == getIntent().getIntExtra("count", -1)) return p;
        return null;
    }

    @SuppressWarnings("deprecation")
    private int isolatedUidOwner(SpaceAnalysisReader.Profile p) {
        try {
            if (p.spec == PracticeSpec.POLAR &&
                    getPackageManager().checkSignatures(getPackageName(), p.pkg) != PackageManager.SIGNATURE_MATCH)
                return -1;
            ServiceInfo service = getPackageManager().getServiceInfo(component(p), PackageManager.GET_META_DATA);
            if (service.enabled && service.exported && PERMISSION.equals(service.permission) &&
                    (service.flags & ServiceInfo.FLAG_ISOLATED_PROCESS) != 0 &&
                    service.metaData != null && p.preset.equals(
                        service.metaData.getString(PracticeSpec.METADATA)))
                return service.applicationInfo.uid;
        } catch (PackageManager.NameNotFoundException | RuntimeException missing) {
            return -1;
        }
        return -1;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) { finish(); return; }
        spec = PracticeSpec.match(getIntent().getStringExtra("pkg"),
            getIntent().getLongExtra("version", -1L), getIntent().getStringExtra("preset"));
        if (spec == null) { finish(); return; }
        session = new PracticeSession(spec);
        startMask = getIntent().getIntExtra("mask", -1);
        buildScreen();
        lightSystemBars(this);
        String publisher = getIntent().getStringExtra("publisher");
        String hash = getIntent().getStringExtra("hash");
        if (publisher == null || hash == null) { end("Выберите игру в Companion."); return; }
        try {
            getContentResolver().registerContentObserver(
                Uri.parse("content://" + publisher + ".space-menu"), true, changes);
            observing = true;
        } catch (RuntimeException unavailable) {
            end("Невозможно отслеживать отзыв профиля.");
            return;
        }
        main.postDelayed(timeout, 20000);
        io.execute(() -> {
            SpaceAnalysisReader.Profile p = find(publisher, hash);
            int uid = p != null && SpaceAnalysisReader.verifies(this, p) ? isolatedUidOwner(p) : -1;
            main.post(() -> {
                if (ended) return;
                if (uid < 0) { end("Проверьте версию и файлы игры в ModKit."); return; }
                profile = p;
                gameUid = uid;
                try {
                    bound = bindService(new Intent().setComponent(component(p)), connection, BIND_AUTO_CREATE);
                } catch (RuntimeException unavailable) {
                    bound = false;
                }
                if (!bound) end("Не удалось подключить изолированный процесс.");
            });
        });
    }

    private void command(int operation, int mask) {
        if (ended || remote == null || (operation != PracticeSession.OPEN && !session.ready())) return;
        int serial = session.request(operation, mask);
        controls(false);
        main.removeCallbacks(timeout);
        main.postDelayed(timeout, 15000);
        io.execute(() -> {
            boolean valid = SpaceAnalysisReader.verifies(this, profile) && isolatedUidOwner(profile) == gameUid;
            main.post(() -> {
                if (ended) return;
                if (!valid) { end("Профиль изменён или недоступен. Тренировка завершена."); return; }
                Message message = Message.obtain(null, serial, operation, mask);
                message.replyTo = replies;
                try { remote.send(message); }
                catch (RemoteException unavailable) { end("Связь с игрой прервана."); }
            });
        });
    }

    private boolean receive(Message result) {
        if (ended) return true;
        if (!session.accept(result.what, result.sendingUid, getApplicationInfo().uid, gameUid,
                result.arg1, result.arg2)) {
            end("Некорректный ответ игры. Сеанс закрыт.");
            return true;
        }
        main.removeCallbacks(timeout);
        status.setText("Изолированный сеанс активен");
        identity.setText("UID сеанса " + session.uid() + "  ·  игры " + gameUid +
                "  ·  Companion " + getApplicationInfo().uid);
        if (track != null) {
            track.update(session.distance(), session.flags() != 0);
            counters.setText("Маршрут · " + session.distance() + " из 20 км");
            if (session.finished()) status.setText("Финиш · рейс завершён");
        } else {
            counters.setText("Здоровье " + session.health() + "  ·  Путь " + session.distance());
        }
        boolean fast = (session.flags() & PracticeSession.DOUBLE_STEP) != 0;
        boolean protectedNow = (session.flags() & PracticeSession.SHIELD) != 0;
        movement.setText(spec.primaryLabel() + (spec == PracticeSpec.POLAR ?
            (fast ? " включено" : " выключено") : (fast ? " включён" : " выключен")));
        shield.setText(protectedNow ? "Щит включён" : "Щит выключен");
        movement.setBackgroundTintList(android.content.res.ColorStateList.valueOf(fast ? TEAL : INK));
        shield.setBackgroundTintList(android.content.res.ColorStateList.valueOf(protectedNow ? TEAL : INK));
        controls(!session.finished());
        if (session.finished()) {
            movement.setVisibility(View.GONE);
            step.setText("Дистанция пройдена");
            step.setAlpha(0.55f);
        }
        return true;
    }

    private void controls(boolean enabled) {
        for (Button button : new Button[]{movement, shield, step, hit}) button.setEnabled(enabled);
    }

    private TextView label(LinearLayout parent, String copy, int size, boolean bold) {
        TextView view = new TextView(this);
        view.setText(copy);
        view.setTextSize(size);
        view.setTextColor(INK);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        view.setPadding(0, padding / 3, 0, padding / 3);
        parent.addView(view);
        return view;
    }

    private Button action(LinearLayout parent, String copy, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(copy);
        button.setTextColor(Color.WHITE);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(INK));
        button.setOnClickListener(listener);
        parent.addView(button);
        return button;
    }

    private void buildScreen() {
        padding = Math.round(20 * getResources().getDisplayMetrics().density);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xfff4f7f8);
        if (Build.VERSION.SDK_INT >= 35) {
            scroll.setOnApplyWindowInsetsListener((v, w) -> {
                android.graphics.Insets insets = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(insets.left, insets.top, insets.right, insets.bottom);
                return w;
            });
        }
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(padding, padding, padding, padding);
        scroll.addView(page);
        label(page, spec == PracticeSpec.POLAR ? "Полярный рейс" : "ModKit Test Game", 15, true).setTextColor(TEAL);
        label(page, "Тренировка", 28, true);
        LinearLayout summary = new LinearLayout(this);
        summary.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xffdbf4ea);
        background.setCornerRadius(padding * 0.7f);
        summary.setBackground(background);
        summary.setPadding(padding, padding / 2, padding, padding / 2);
        page.addView(summary);
        status = label(summary, "Проверяем профиль и файлы…", 15, false);
        counters = label(summary, "Подключаем игру…", 21, true);
        if (spec == PracticeSpec.POLAR) {
            track = new PolarTrack(this);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, padding * 6);
            size.topMargin = padding / 2;
            page.addView(track, size);
        } else label(page, "Профиль", 18, true);
        movement = action(page, spec.primaryLabel(), v -> command(PracticeSession.CONFIGURE,
            session.flags() ^ PracticeSession.DOUBLE_STEP));
        shield = action(page, "Щит", v -> command(PracticeSession.CONFIGURE,
            session.flags() ^ PracticeSession.SHIELD));
        if (spec.hasShield()) label(page, "Действия", 18, true);
        step = action(page, track == null ? "Сделать шаг" : "Ехать", v -> command(PracticeSession.STEP, session.flags()));
        hit = action(page, "Получить удар", v -> command(PracticeSession.HIT, session.flags()));
        if (!spec.hasShield()) {
            shield.setVisibility(View.GONE);
            hit.setVisibility(View.GONE);
        }
        controls(false);
        identity = label(page, "", 12, false);
        reminder = label(page, "При выходе из тренировки или сворачивании приложения прогресс сбросится.", 14, false);
        action(page, "Вернуться к играм", v -> finish());
        setContentView(scroll);
    }

    private void end(String message) {
        if (ended) return;
        ended = true;
        main.removeCallbacks(timeout);
        if (session != null) session.close();
        if (observing) getContentResolver().unregisterContentObserver(changes);
        if (bound) unbindService(connection);
        remote = null;
        io.shutdownNow();
        if (status != null) {
            status.setText(message);
            GradientDrawable closed = new GradientDrawable();
            closed.setColor(0xffe4e9ec);
            closed.setCornerRadius(padding * 0.7f);
            ((View) status.getParent()).setBackground(closed);
            if (track != null) track.setVisibility(View.GONE);
            movement.setText(track == null ? "Шаг ×2 недоступен" : "Турбо недоступно");
            shield.setText("Щит недоступен");
            for (Button button : new Button[]{movement, shield, step, hit}) {
                button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffdce4e8));
                button.setTextColor(0xff526575);
            }
            counters.setText("Сеанс закрыт");
            identity.setVisibility(View.GONE);
            reminder.setVisibility(View.GONE);
            controls(false);
        }
    }

    @Override protected void onStop() {
        end("Сеанс закрыт");
        super.onStop();
        finish();
    }

    @Override protected void onDestroy() {
        end("Сеанс закрыт");
        super.onDestroy();
    }
}
