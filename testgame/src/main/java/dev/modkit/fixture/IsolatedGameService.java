package dev.modkit.fixture;

import android.app.Service;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;

/** One transient, offline game. No files, account data or commands from other apps. */
public final class IsolatedGameService extends Service {
    private static final int OPEN = 1, CONFIGURE = 2, STEP = 3, HIT = 4;
    private static final int DOUBLE_STEP = 1, SHIELD = 2;
    private Session session;

    @Override public IBinder onBind(Intent intent) {
        session = new Session();
        return new Messenger(new Handler(Looper.getMainLooper(), session::receive)).getBinder();
    }

    @Override public boolean onUnbind(Intent intent) {
        if (session != null) session.closed = true;
        session = null;
        return false;
    }

    private static final class Session {
        final PlayerStats player = new PlayerStats();
        final MovementStats movement = new MovementStats();
        Messenger client;
        int uid, sequence, flags;
        boolean closed;

        boolean receive(Message request) {
            if (closed || request.replyTo == null || request.sendingUid < 0 ||
                    request.what != sequence + 1 || request.arg2 < 0 || request.arg2 > 3) return true;
            if (client == null) {
                if (request.arg1 != OPEN || request.arg2 != (DOUBLE_STEP | SHIELD)) return true;
                client = request.replyTo;
                uid = request.sendingUid;
                flags = request.arg2;
            } else {
                if (uid != request.sendingUid || !client.equals(request.replyTo)) return true;
                if (request.arg1 == CONFIGURE) flags = request.arg2;
                else if (request.arg2 != flags) return true;
                else if (request.arg1 == STEP) {
                    movement.step();
                    if ((flags & DOUBLE_STEP) != 0) movement.step();
                } else if (request.arg1 == HIT) {
                    if ((flags & SHIELD) == 0) player.hit();
                } else return true;
            }
            // Only primitive fields cross the boundary. The game owns both counters.
            Message result = Message.obtain(null, ++sequence, (player.getHealth() << 2) | flags,
                movement.traveled());
            try {
                client.send(result);
            } catch (RemoteException unavailable) {
                closed = true;
            }
            return true;
        }
    }
}
