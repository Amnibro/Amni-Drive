package com.amni.drive.media;
public final class IncomingMsg {
    public final String pkg, appLabel, sender, text;
    public final long at;
    public IncomingMsg(String pkg, String appLabel, String sender, String text, long at) {
        this.pkg = pkg; this.appLabel = appLabel; this.sender = sender; this.text = text; this.at = at;
    }
}
