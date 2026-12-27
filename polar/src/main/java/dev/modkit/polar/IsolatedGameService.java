package dev.modkit.polar;

import dev.modkit.practice.PracticeSpec;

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
    private static final int OPEN = 1, CONFIGURE = 2, STEP = 3;
    private static final int TURBO = 1;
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
        final Route route = new Route();
        Messenger client;
        int uid, sequence, flags;
        boolean closed;

        boolean receive(Message request) {
            if (closed || request.replyTo == null || request.sendingUid < 0 ||
                    request.what != sequence + 1 || !PracticeSpec.POLAR.valid(request.arg2)) return true;
            if (client == null) {
                if (request.arg1 != OPEN) return true;
                client = request.replyTo;
                uid = request.sendingUid;
                flags = request.arg2;
            } else {
                if (uid != request.sendingUid || !client.equals(request.replyTo)) return true;
                if (request.arg1 == CONFIGURE) flags = request.arg2;
                else if (request.arg2 != flags) return true;
                else if (request.arg1 == STEP && route.distance() < PracticeSpec.FINISH)
                    route.drive((flags & TURBO) != 0);
                else return true;
            }
            // This course has no health or damage channel.
            Message result = Message.obtain(null, ++sequence, flags, route.distance());
            try {
                client.send(result);
            } catch (RemoteException unavailable) {
                closed = true;
            }
            return true;
        }
    }
}
