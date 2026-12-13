package com.amni.drive.media;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
public final class MessageFeedTest {
    private static IncomingMsg msg(String sender, String text, long at) { return new IncomingMsg("com.google.android.apps.messaging", "Messages", sender, text, at); }
    @Test public void postPublishesLatest() {
        MessageFeed.post(msg("Mom", "dinner?", 1L), "k1|1");
        assertEquals("Mom", MessageFeed.latest.get().sender);
        MessageFeed.dismiss();
    }
    @Test public void duplicateKeyIgnored() {
        MessageFeed.post(msg("Mom", "dinner?", 2L), "k2|2");
        MessageFeed.dismiss();
        MessageFeed.post(msg("Mom", "dinner?", 2L), "k2|2");
        assertNull(MessageFeed.latest.get());
    }
    @Test public void newKeyReplaces() {
        MessageFeed.post(msg("Mom", "dinner?", 3L), "k3|3");
        MessageFeed.post(msg("Bro", "yo", 4L), "k4|4");
        assertEquals("Bro", MessageFeed.latest.get().sender);
        MessageFeed.dismiss();
    }
    @Test public void dismissClears() {
        MessageFeed.post(msg("Mom", "x", 5L), "k5|5");
        MessageFeed.dismiss();
        assertNull(MessageFeed.latest.get());
    }
}
