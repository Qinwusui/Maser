package xyz.liusui.maser.plugins.n2n;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import org.json.JSONObject;
import xyz.liusui.maser.vpn.VpnEngine;
import xyz.liusui.maser.vpn.VpnHost;
import xyz.liusui.maser.plugins.n2n.model.EdgeCmd;
import xyz.liusui.maser.plugins.n2n.model.EdgeStatus;

/** Native library resolves inside the verified plugin class loader. */
public final class N2nEngine implements VpnEngine {
    static { System.loadLibrary("maser_n2n"); }
    private volatile VpnHost host;
    private volatile String address;
    private int mtu;
    private boolean started;
    private native String nativeSelfTest();
    private native boolean nativeStart(EdgeCmd cmd);
    private native void nativeStop();

    @Override public String selfTest() { return nativeSelfTest(); }

    @Override public synchronized void start(VpnHost host, String configJson) throws Exception {
        if (started) throw new IllegalStateException("n2n_already_started");
        if (host == null) throw new IllegalArgumentException("n2n_missing_host");
        EdgeCmd cmd = parseConfig(configJson);
        this.host = host;
        address = null;
        mtu = cmd.mtu;
        try {
            if (!nativeStart(cmd)) throw new IllegalStateException("n2n_native_start");
            started = true;
        } catch (RuntimeException | Error e) {
            this.host = null;
            address = null;
            throw e;
        }
    }

    @Override public synchronized void stop() {
        // Clear callbacks first; nativeStop joins the worker before releasing its refs.
        host = null;
        if (started) nativeStop();
        started = false;
        address = null;
    }

    // JNI callbacks deliberately do not acquire the lifecycle monitor: stop joins the worker.
    public boolean protect(int fd) {
        VpnHost h = host;
        return h != null && h.protect(fd);
    }

    public int EstablishVpnService(String ip, int prefix) {
        if (!EdgeCmd.checkIPV4(ip) || prefix < 0 || prefix > 32) return -1;
        VpnHost h = host;
        if (h == null) return -1;
        int fd = h.establish(ip, prefix, mtu, new String[]{networkRoute(ip, prefix)});
        if (fd >= 0) address = ip;
        return fd;
    }

    public void reportEdgeStatus(int code) {
        VpnHost h = host;
        if (h == null) return;
        EdgeStatus s = new EdgeStatus();
        if (code < 0 || code >= EdgeStatus.RunningStatus.values().length) {
            h.failed("n2n_invalid_status");
            return;
        }
        s.runningStatus = EdgeStatus.RunningStatus.values()[code];
        switch (s.runningStatus) {
            case CONNECTED:
                String ip = address;
                // Registration during bootstrap is not yet a usable VPN.
                if (ip != null) h.connected(ip);
                break;
            case CONNECTING:
            case SUPERNODE_DISCONNECT: h.reconnecting(); break;
            case FAILED: h.failed("n2n_native_failure"); break;
            case DISCONNECT: h.failed("n2n_disconnected"); break;
        }
    }

    static EdgeCmd parseConfig(String json) throws Exception {
        JSONObject c = new JSONObject(json);
        int version = c.getInt("version");
        int mode = c.getInt("ipMode");
        int mtu = c.getInt("mtu");
        String mask = c.getString("netmask");
        String node = c.getString("supernodeAddr");
        String community = c.getString("community");
        String key = c.getString("encryptionKey");
        String cipher = c.getString("encryptionMode");
        boolean header = c.getBoolean("headerEnc");
        String ip = c.optString("ipAddr", "");
        if (version != 3 || (mode != 0 && mode != 1) || mtu < 576 || mtu > 1500
                || !EdgeCmd.checkIPV4(mask) || maskPrefix(mask) < 0
                || !validNode(node) || !bounded(community, 20) || community.isEmpty()
                || !bounded(key, 4096) || key.isEmpty()
                || !(cipher.equals("AES-CBC") || cipher.equals("ChaCha20")
                     || cipher.equals("Speck") || cipher.equals("Speck-CTR") || cipher.equals("Twofish"))
                || (mode == 0 && !EdgeCmd.checkIPV4(ip))) {
            throw new IllegalArgumentException("n2n_invalid_config");
        }
        byte[] mac = new byte[6];
        new SecureRandom().nextBytes(mac);
        mac[0] = (byte)((mac[0] & 0xfc) | 2);
        StringBuilder m = new StringBuilder();
        for (byte b : mac) { if (m.length() > 0) m.append(':'); m.append(String.format(java.util.Locale.ROOT, "%02x", b & 255)); }
        return new EdgeCmd(3, mode, mode == 1 ? "" : ip, mask, new String[]{node}, community,
                key, "Maser", "", m.toString(), mtu, "", 0, true, 0, false, false,
                false, -1, -1, "/dev/null", "", "", cipher, header);
    }

    private static boolean bounded(String s, int max) {
        return s.indexOf('\0') < 0 && s.getBytes(StandardCharsets.UTF_8).length <= max;
    }
    private static boolean validNode(String s) {
        if (!bounded(s, 47) || !s.matches("[A-Za-z0-9._-]+:[0-9]{1,5}")) return false;
        int port = Integer.parseInt(s.substring(s.indexOf(':') + 1));
        return port > 0 && port <= 65535;
    }
    static int maskPrefix(String mask) {
        if (!EdgeCmd.checkIPV4(mask)) return -1;
        long bits = ipv4(mask);
        long inverse = (~bits) & 0xffffffffL;
        return (inverse & (inverse + 1)) == 0 ? Long.bitCount(bits) : -1;
    }
    private static long ipv4(String ip) {
        long bits = 0;
        for (String part : ip.split("\\.")) bits = (bits << 8) | Integer.parseInt(part);
        return bits;
    }
    static String networkRoute(String ip, int prefix) {
        long mask = prefix == 0 ? 0 : (0xffffffffL << (32 - prefix)) & 0xffffffffL;
        long net = ipv4(ip) & mask;
        return ((net >>> 24) & 255) + "." + ((net >>> 16) & 255) + "." + ((net >>> 8) & 255) + "." + (net & 255) + "/" + prefix;
    }
}
