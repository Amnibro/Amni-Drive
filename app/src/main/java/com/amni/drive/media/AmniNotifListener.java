package com.amni.drive.media;
import android.app.Notification;
import android.media.session.MediaSession;
import android.os.Build;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import com.amni.drive.AmniDriveApp;
import com.amni.drive.voice.CarVoiceSpeaker;
import com.amni.drive.wire.CarSession;
public final class AmniNotifListener extends NotificationListenerService {
    private static final String[] MSG_PKGS = { "messaging", ".mms", "whatsapp", "telegram", "signal", "messenger", "amni.chat" };
    @Override public void onListenerConnected() {
        super.onListenerConnected();
        try { MediaSessionBridge.start(getApplicationContext()); } catch (Throwable ignored) {}
    }
    @SuppressWarnings("deprecation")
    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn == null || getPackageName().equals(sbn.getPackageName())) return;
            Notification n = sbn.getNotification();
            if (n == null || n.extras == null) return;
            MediaSession.Token token = Build.VERSION.SDK_INT >= 33 ? n.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token.class) : n.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION);
            if (token != null || Notification.CATEGORY_TRANSPORT.equals(n.category)) {
                MediaSessionBridge.fromMediaNotification(getApplicationContext(), sbn, token);
                return;
            }
            String lowPkg = sbn.getPackageName() != null ? sbn.getPackageName().toLowerCase() : "";
            boolean known = false;
            for (String p : MSG_PKGS) if (lowPkg.contains(p)) { known = true; break; }
            if (!Notification.CATEGORY_MESSAGE.equals(n.category) && !known) return;
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
            CharSequence senderCs = n.extras.getCharSequence(Notification.EXTRA_TITLE);
            String sender = senderCs != null ? senderCs.toString() : "";
            if (sender.trim().isEmpty()) return;
            CharSequence textCs = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            String text = textCs != null ? textCs.toString() : "";
            String label = MediaBrowserHub.appLabelFor(this, sbn.getPackageName());
            String key = sbn.getKey() + "|" + sbn.getPostTime();
            IncomingMsg was = MessageFeed.latest.get();
            MessageFeed.post(new IncomingMsg(sbn.getPackageName(), label, sender, text, sbn.getPostTime()), key);
            if (MessageFeed.latest.get() != was && Boolean.TRUE.equals(CarSession.live.get()) && getApplicationContext() instanceof AmniDriveApp) {
                AmniDriveApp app = (AmniDriveApp) getApplicationContext();
                if (app.configStore.current().msgAutoRead) {
                    CarVoiceSpeaker.speak(app, !text.trim().isEmpty() ? "Message from " + sender + " on " + label + ": " + text : "New message from " + sender + " on " + label);
                }
            }
        } catch (Throwable ignored) {}
    }
}
