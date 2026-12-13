package com.amni.drive.phone;
import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Build;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;
import android.telephony.PhoneStateListener;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;
import com.amni.drive.Bg;
import com.amni.drive.StateBox;
import com.amni.drive.helium.HeliumCore;
import com.amni.drive.helium.HeliumSettings;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
public final class CarPhoneBridge {
    private static final class ContactRow {
        final String name, number, meta;
        final int score;
        ContactRow(String name, String number, String meta, int score) { this.name = name; this.number = number; this.meta = meta; this.score = score; }
    }
    public static final StateBox<Integer> callState = new StateBox<>(0);
    public static final StateBox<String> callTitle = new StateBox<>("");
    public static final StateBox<String> callSub = new StateBox<>("");
    public static final StateBox<Boolean> callMuted = new StateBox<>(false);
    public static final StateBox<Boolean> callSpeaker = new StateBox<>(false);
    public static final StateBox<Integer> callSecs = new StateBox<>(0);
    private static final Object LOCK = new Object();
    private static final List<String> activeRowNumbers = new ArrayList<>();
    private static volatile boolean started = false;
    private static volatile long callStartMs = 0L;
    private static volatile String lastDialedNumber = "", lastDialedName = "";
    private static Object telephonyCb;
    private static ScheduledFuture<?> timerTask;
    private CarPhoneBridge() {}
    public static boolean hasPerm(Context ctx, String perm) {
        return ctx != null && ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }
    @SuppressWarnings("deprecation")
    public static void start(Context ctx) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext();
        synchronized (LOCK) {
            if (started) { syncAudioFlags(app); return; }
            if (hasPerm(app, Manifest.permission.READ_PHONE_STATE)) {
                TelephonyManager tm = (TelephonyManager) app.getSystemService(Context.TELEPHONY_SERVICE);
                if (tm != null) {
                    try {
                        if (Build.VERSION.SDK_INT >= 31) {
                            TelephonyCallback cb = new CallCb(app);
                            tm.registerTelephonyCallback(app.getMainExecutor(), cb);
                            telephonyCb = cb;
                        } else {
                            PhoneStateListener psl = new PhoneStateListener() {
                                @Override public void onCallStateChanged(int state, String incomingNumber) { handleCallState(app, state, incomingNumber); }
                            };
                            tm.listen(psl, PhoneStateListener.LISTEN_CALL_STATE);
                            telephonyCb = psl;
                        }
                        handleCallState(app, tm.getCallState(), null);
                    } catch (Throwable ignored) {}
                }
            }
            if (timerTask == null) {
                timerTask = Bg.SCHED.scheduleAtFixedRate(() -> {
                    int st = callState.get();
                    if (st == 2 && callStartMs > 0L) callSecs.set((int) Math.max(0L, (System.currentTimeMillis() - callStartMs) / 1000L));
                    if (st != 0) syncAudioFlags(app);
                }, 1000L, 1000L, TimeUnit.MILLISECONDS);
            }
            started = true;
        }
    }
    @SuppressWarnings("deprecation")
    public static void stop(Context ctx) {
        synchronized (LOCK) {
            if (!started) return;
            started = false;
            if (timerTask != null) { timerTask.cancel(false); timerTask = null; }
            if (ctx != null && telephonyCb != null) {
                TelephonyManager tm = (TelephonyManager) ctx.getApplicationContext().getSystemService(Context.TELEPHONY_SERVICE);
                if (tm != null) {
                    try {
                        if (Build.VERSION.SDK_INT >= 31 && telephonyCb instanceof TelephonyCallback) tm.unregisterTelephonyCallback((TelephonyCallback) telephonyCb);
                        else if (telephonyCb instanceof PhoneStateListener) tm.listen((PhoneStateListener) telephonyCb, PhoneStateListener.LISTEN_NONE);
                    } catch (Throwable ignored) {}
                }
                telephonyCb = null;
            }
        }
    }
    private static final class CallCb extends TelephonyCallback implements TelephonyCallback.CallStateListener {
        private final Context app;
        CallCb(Context app) { this.app = app; }
        @Override public void onCallStateChanged(int state) { handleCallState(app, state, null); }
    }
    private static void handleCallState(Context app, int rawState, String incomingNumber) {
        int mapped = rawState == TelephonyManager.CALL_STATE_RINGING ? 1 : rawState == TelephonyManager.CALL_STATE_OFFHOOK ? 2 : 0;
        int prev = callState.get();
        if (mapped == 2 && prev != 2) {
            callStartMs = System.currentTimeMillis();
            callSecs.set(0);
        } else if (mapped == 0) {
            callStartMs = 0L;
            callSecs.set(0);
            callTitle.set("");
            callSub.set("");
        }
        if (mapped != 0) {
            String num = incomingNumber != null && !incomingNumber.trim().isEmpty() ? incomingNumber.trim() : lastDialedNumber;
            String resolved = lookupContactName(app, num);
            String title = resolved != null && !resolved.isEmpty() ? resolved : (!lastDialedName.isEmpty() && mapped == 2 ? lastDialedName : (!num.isEmpty() ? HeliumCore.phoneFormat(num) : (mapped == 1 ? "Incoming Call" : "Active Call")));
            callTitle.set(title);
            callSub.set(mapped == 1 ? "Incoming call" : "Car audio");
            syncAudioFlags(app);
        }
        callState.set(mapped);
    }
    @SuppressWarnings("deprecation")
    private static void syncAudioFlags(Context app) {
        AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        try {
            callMuted.set(am.isMicrophoneMute());
            if (Build.VERSION.SDK_INT >= 31) {
                AudioDeviceInfo dev = am.getCommunicationDevice();
                callSpeaker.set(dev != null && dev.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER);
            } else {
                callSpeaker.set(am.isSpeakerphoneOn());
            }
        } catch (Throwable ignored) {}
    }
    public static String lookupContactName(Context ctx, String number) {
        if (ctx == null || number == null || number.trim().isEmpty() || !hasPerm(ctx, Manifest.permission.READ_CONTACTS)) return null;
        Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
        try (Cursor c = ctx.getContentResolver().query(uri, new String[] { ContactsContract.PhoneLookup.DISPLAY_NAME }, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Throwable ignored) {}
        return null;
    }
    public static String loadRows(Context ctx, int tab, String filterQuery) {
        List<String> nums = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        String q = filterQuery == null ? "" : filterQuery.trim();
        if (tab == 0) buildRecentsRows(ctx, q, sb, nums);
        else buildContactsRows(ctx, q, sb, nums);
        synchronized (LOCK) {
            activeRowNumbers.clear();
            activeRowNumbers.addAll(nums);
        }
        return sb.toString();
    }
    private static void buildRecentsRows(Context ctx, String q, StringBuilder sb, List<String> nums) {
        if (!hasPerm(ctx, Manifest.permission.READ_CALL_LOG)) {
            sb.append("N\tGrant Call Log permission in Setup to view recent calls, or tap KEYPAD to dial.\n");
            nums.add("");
            return;
        }
        SimpleDateFormat fmt = new SimpleDateFormat("MMM d h:mm a", Locale.US);
        Set<String> seen = new HashSet<>();
        int count = 0;
        String[] proj = { CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE };
        try (Cursor c = ctx.getContentResolver().query(CallLog.Calls.CONTENT_URI, proj, null, null, CallLog.Calls.DATE + " DESC")) {
            if (c != null) {
                sb.append("H\tRECENT CALLS\n");
                nums.add("");
                while (c.moveToNext() && count < 35) {
                    String rawNum = c.getString(1);
                    if (rawNum == null || rawNum.trim().isEmpty()) continue;
                    String digits = HeliumCore.phoneDigits(rawNum);
                    if (digits.isEmpty() || seen.contains(digits)) continue;
                    String cached = c.getString(0);
                    String name = cached != null && !cached.trim().isEmpty() ? cached.trim() : HeliumCore.phoneFormat(rawNum);
                    if (!q.isEmpty() && HeliumCore.contactScore(q, name) == 0 && !digits.contains(q)) continue;
                    seen.add(digits);
                    if (lastDialedNumber.isEmpty()) { lastDialedNumber = digits; lastDialedName = name; }
                    int type = c.getInt(2);
                    String tLbl = type == CallLog.Calls.INCOMING_TYPE ? "Incoming" : type == CallLog.Calls.OUTGOING_TYPE ? "Outgoing" : type == CallLog.Calls.MISSED_TYPE ? "Missed" : "Call";
                    String when = fmt.format(new Date(c.getLong(3)));
                    sb.append("B\t").append(HeliumSettings.clean(name)).append('\t').append(HeliumCore.phoneFormat(rawNum)).append(" · ").append(tLbl).append(" · ").append(when).append("\tCALL\n");
                    nums.add(digits);
                    count++;
                }
            }
        } catch (Throwable ignored) {}
        if (count == 0) {
            sb.append("N\tNo recent calls match. Tap KEYPAD to dial or VOICE to say Call <name>.\n");
            nums.add("");
        }
    }
    private static void buildContactsRows(Context ctx, String q, StringBuilder sb, List<String> nums) {
        if (!hasPerm(ctx, Manifest.permission.READ_CONTACTS)) {
            sb.append("N\tGrant Contacts permission in Setup to browse & voice-dial contacts.\n");
            nums.add("");
            return;
        }
        List<ContactRow> rows = queryContacts(ctx, q);
        if (rows.isEmpty()) {
            sb.append("N\t").append(q.isEmpty() ? "No phone contacts found." : "No contacts matched '" + HeliumSettings.clean(q) + "'.").append('\n');
            nums.add("");
            return;
        }
        sb.append("H\t").append(q.isEmpty() ? "CONTACTS" : "MATCHING CONTACTS").append('\n');
        nums.add("");
        int limit = Math.min(rows.size(), 45);
        for (int i = 0; i < limit; i++) {
            ContactRow r = rows.get(i);
            sb.append("B\t").append(HeliumSettings.clean(r.name)).append('\t').append(HeliumCore.phoneFormat(r.number)).append(r.meta.isEmpty() ? "" : " · " + r.meta).append("\tCALL\n");
            nums.add(r.number);
        }
    }
    private static List<ContactRow> queryContacts(Context ctx, String q) {
        List<ContactRow> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String[] proj = { ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.STARRED };
        String sort = ContactsContract.CommonDataKinds.Phone.STARRED + " DESC, " + ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC";
        try (Cursor c = ctx.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, proj, null, null, sort)) {
            if (c != null) {
                while (c.moveToNext()) {
                    String nm = c.getString(0), rawNum = c.getString(1);
                    if (nm == null || rawNum == null) continue;
                    String digits = HeliumCore.phoneDigits(rawNum);
                    if (digits.length() < 3) continue;
                    String key = nm.toLowerCase(Locale.US) + "|" + digits;
                    if (seen.contains(key)) continue;
                    int score = q.isEmpty() ? (c.getInt(2) != 0 ? 90 : 50) : Math.max(HeliumCore.contactScore(q, nm), digits.contains(q) ? 70 : 0);
                    if (!q.isEmpty() && score < 50) continue;
                    seen.add(key);
                    out.add(new ContactRow(nm.trim(), digits, c.getInt(2) != 0 ? "Favorite" : "Phone", score));
                    if (q.isEmpty() && out.size() >= 80) break;
                }
            }
        } catch (Throwable ignored) {}
        if (!q.isEmpty()) out.sort(Comparator.comparingInt((ContactRow r) -> -r.score).thenComparing(r -> r.name.toLowerCase(Locale.US)));
        return out;
    }
    public static boolean tapRow(Context ctx, int rowIdx) {
        String num;
        synchronized (LOCK) { num = (rowIdx >= 0 && rowIdx < activeRowNumbers.size()) ? activeRowNumbers.get(rowIdx) : ""; }
        return !num.isEmpty() && placeCall(ctx, num);
    }
    public static boolean redial(Context ctx) {
        if (!lastDialedNumber.isEmpty()) return placeCall(ctx, lastDialedNumber);
        if (hasPerm(ctx, Manifest.permission.READ_CALL_LOG)) {
            try (Cursor c = ctx.getContentResolver().query(CallLog.Calls.CONTENT_URI, new String[] { CallLog.Calls.NUMBER }, null, null, CallLog.Calls.DATE + " DESC")) {
                if (c != null && c.moveToFirst()) {
                    String d = HeliumCore.phoneDigits(c.getString(0));
                    if (!d.isEmpty()) return placeCall(ctx, d);
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }
    public static String callByVoice(Context ctx, String query) {
        if (ctx == null || query == null || query.trim().isEmpty()) return null;
        String q = query.trim();
        String digits = HeliumCore.phoneDigits(q);
        if (digits.length() >= 7) {
            placeCall(ctx, digits);
            return HeliumCore.phoneFormat(digits);
        }
        if (!hasPerm(ctx, Manifest.permission.READ_CONTACTS)) return null;
        List<ContactRow> matches = queryContacts(ctx, q);
        if (matches.isEmpty()) return null;
        ContactRow best = matches.get(0);
        lastDialedName = best.name;
        placeCall(ctx, best.number);
        return best.name;
    }
    @SuppressLint("MissingPermission")
    public static boolean placeCall(Context ctx, String numberOrEmpty) {
        if (ctx == null) return false;
        String digits = HeliumCore.phoneDigits(numberOrEmpty != null ? numberOrEmpty : "");
        if (digits.isEmpty()) return redial(ctx);
        lastDialedNumber = digits;
        String resolved = lookupContactName(ctx, digits);
        if (resolved != null && !resolved.isEmpty()) lastDialedName = resolved;
        boolean canCall = hasPerm(ctx, Manifest.permission.CALL_PHONE);
        Uri uri = Uri.fromParts("tel", digits, null);
        try {
            Intent i = new Intent(canCall ? Intent.ACTION_CALL : Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return true;
        } catch (Throwable ignored) { return false; }
    }
    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    public static boolean answerCall(Context ctx) {
        if (ctx == null || !hasPerm(ctx, Manifest.permission.ANSWER_PHONE_CALLS)) return false;
        TelecomManager tm = (TelecomManager) ctx.getSystemService(Context.TELECOM_SERVICE);
        if (tm == null) return false;
        try { tm.acceptRingingCall(); return true; } catch (Throwable ignored) { return false; }
    }
    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    public static boolean endCall(Context ctx) {
        if (ctx == null || Build.VERSION.SDK_INT < 28 || !hasPerm(ctx, Manifest.permission.ANSWER_PHONE_CALLS)) return false;
        TelecomManager tm = (TelecomManager) ctx.getSystemService(Context.TELECOM_SERVICE);
        if (tm == null) return false;
        try { return tm.endCall(); } catch (Throwable ignored) { return false; }
    }
    public static void toggleMute(Context ctx) {
        if (ctx == null) return;
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        try {
            boolean next = !am.isMicrophoneMute();
            am.setMicrophoneMute(next);
            callMuted.set(next);
        } catch (Throwable ignored) {}
    }
    @SuppressWarnings("deprecation")
    public static void toggleSpeaker(Context ctx) {
        if (ctx == null) return;
        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        try {
            boolean wantSpkr = !Boolean.TRUE.equals(callSpeaker.get());
            if (Build.VERSION.SDK_INT >= 31) {
                if (wantSpkr) {
                    for (AudioDeviceInfo d : am.getAvailableCommunicationDevices()) {
                        if (d.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) { am.setCommunicationDevice(d); break; }
                    }
                } else {
                    am.clearCommunicationDevice();
                }
            } else {
                am.setSpeakerphoneOn(wantSpkr);
            }
            callSpeaker.set(wantSpkr);
        } catch (Throwable ignored) {}
    }
    public static void sendDtmf(int ascii) {
        int tone = ascii == '0' ? ToneGenerator.TONE_DTMF_0 : ascii == '1' ? ToneGenerator.TONE_DTMF_1 : ascii == '2' ? ToneGenerator.TONE_DTMF_2 : ascii == '3' ? ToneGenerator.TONE_DTMF_3 : ascii == '4' ? ToneGenerator.TONE_DTMF_4 : ascii == '5' ? ToneGenerator.TONE_DTMF_5 : ascii == '6' ? ToneGenerator.TONE_DTMF_6 : ascii == '7' ? ToneGenerator.TONE_DTMF_7 : ascii == '8' ? ToneGenerator.TONE_DTMF_8 : ascii == '9' ? ToneGenerator.TONE_DTMF_9 : ascii == '*' ? ToneGenerator.TONE_DTMF_S : ascii == '#' ? ToneGenerator.TONE_DTMF_P : -1;
        if (tone < 0) return;
        Bg.io(() -> {
            ToneGenerator tg = null;
            try { tg = new ToneGenerator(AudioManager.STREAM_DTMF, 70); tg.startTone(tone, 110); Thread.sleep(130L); }
            catch (Throwable ignored) {}
            finally { if (tg != null) { try { tg.release(); } catch (Throwable ignored) {} } }
        });
    }
}
