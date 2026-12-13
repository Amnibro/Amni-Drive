package com.amni.drive.link;
import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import java.util.function.Consumer;
public final class LinkDiscovery {
    public static final class Peer {
        public final String name, host;
        public final int port;
        public Peer(String name, String host, int port) { this.name = name; this.host = host; this.port = port; }
    }
    private final NsdManager nsd;
    private NsdManager.RegistrationListener reg;
    private NsdManager.DiscoveryListener disc;
    public LinkDiscovery(Context context) { this.nsd = (NsdManager) context.getSystemService(Context.NSD_SERVICE); }
    public void advertise(Consumer<String> onStatus) {
        Consumer<String> st = onStatus != null ? onStatus : s -> {};
        NsdServiceInfo info = new NsdServiceInfo();
        String name = LinkProto.SERVICE_NAME + "-" + Build.MODEL;
        info.setServiceName(name.length() > 40 ? name.substring(0, 40) : name);
        info.setServiceType(LinkProto.SERVICE_TYPE);
        info.setPort(LinkProto.PORT);
        NsdManager.RegistrationListener listener = new NsdManager.RegistrationListener() {
            @Override public void onServiceRegistered(NsdServiceInfo s) { st.accept("NSD · advertising " + s.getServiceName()); }
            @Override public void onRegistrationFailed(NsdServiceInfo s, int c) { st.accept("NSD · advertise fail " + c); }
            @Override public void onServiceUnregistered(NsdServiceInfo s) { st.accept("NSD · unregistered"); }
            @Override public void onUnregistrationFailed(NsdServiceInfo s, int c) {}
        };
        reg = listener;
        try { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener); } catch (Exception e) { st.accept("NSD · " + e.getMessage()); }
    }
    @SuppressWarnings("deprecation")
    public void browse(Consumer<Peer> onPeer, Consumer<String> onStatus) {
        Consumer<String> st = onStatus != null ? onStatus : s -> {};
        NsdManager.DiscoveryListener listener = new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String r) { st.accept("NSD · browsing"); }
            @Override public void onServiceFound(NsdServiceInfo service) {
                if (service.getServiceType() == null || !service.getServiceType().contains("amni-link")) return;
                nsd.resolveService(service, new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo s, int c) { st.accept("NSD · resolve fail " + c); }
                    @Override public void onServiceResolved(NsdServiceInfo s) {
                        if (s.getHost() == null || s.getHost().getHostAddress() == null) return;
                        String host = s.getHost().getHostAddress();
                        onPeer.accept(new Peer(s.getServiceName(), host, s.getPort()));
                        st.accept("NSD · found " + s.getServiceName() + " @ " + host + ":" + s.getPort());
                    }
                });
            }
            @Override public void onServiceLost(NsdServiceInfo s) { st.accept("NSD · lost " + s.getServiceName()); }
            @Override public void onDiscoveryStopped(String r) {}
            @Override public void onStartDiscoveryFailed(String r, int c) { st.accept("NSD · browse fail " + c); }
            @Override public void onStopDiscoveryFailed(String r, int c) {}
        };
        disc = listener;
        try { nsd.discoverServices(LinkProto.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener); } catch (Exception e) { st.accept("NSD · " + e.getMessage()); }
    }
    public void stop() {
        if (reg != null) { try { nsd.unregisterService(reg); } catch (Throwable ignored) {} reg = null; }
        if (disc != null) { try { nsd.stopServiceDiscovery(disc); } catch (Throwable ignored) {} disc = null; }
    }
}
