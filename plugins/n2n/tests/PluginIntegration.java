import dalvik.system.DexClassLoader;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import xyz.liusui.maser.vpn.VpnEngine;
import xyz.liusui.maser.vpn.VpnHost;

public final class PluginIntegration {
    static Class<?> engineClass;
    static int supernodePort;
    static String config(String cipher, boolean header, int mode) {
        return "{\"version\":3,\"ipMode\":" + mode + ",\"ipAddr\":\"10.77.0.20\",\"netmask\":\"255.255.255.0\",\"supernodeAddr\":\"127.0.0.1:" + supernodePort + "\",\"community\":\"test-" + cipher.replace("-", "") + header + "\",\"encryptionKey\":\"local-test-key\",\"encryptionMode\":\"" + cipher + "\",\"mtu\":1400,\"headerEnc\":" + header + "}";
    }
    static final class Host implements VpnHost {
        final CountDownLatch connected = new CountDownLatch(1);
        final CountDownLatch failed = new CountDownLatch(1);
        volatile String error;
        volatile String address;
        volatile int protects, establishes;
        boolean denyProtect, denyTun, throwProtect, throwTun;
        ParcelFileDescriptor peer;
        public boolean protect(int fd) { protects++; if (throwProtect) throw new IllegalStateException("test"); return !denyProtect; }
        public int establish(String ip, int prefix, int mtu, String[] routes) {
            establishes++;
            if (throwTun) throw new IllegalStateException("test");
            if (denyTun) return -1;
            check(prefix == 24 && mtu == 1400, "TUN prefix/mtu");
            check(routes.length == 1 && routes[0].endsWith("/24"), "TUN subnet route");
            check(protects > 0, "protect before TUN");
            try {
                ParcelFileDescriptor[] pair = ParcelFileDescriptor.createSocketPair();
                peer = pair[1];
                address = ip;
                return pair[0].detachFd();
            } catch (Exception e) { throw new RuntimeException(e); }
        }
        public void connected(String ip) { check(ip.equals(address), "connected uses assigned IP"); connected.countDown(); }
        public void reconnecting() { }
        public void failed(String code) { error = code; failed.countDown(); }
        void close() throws Exception { if (peer != null) peer.close(); }
    }
    static void check(boolean yes, String what) { if (!yes) throw new AssertionError(what); }
    static VpnEngine engine() throws Exception { return (VpnEngine)engineClass.getConstructor().newInstance(); }
    static int fds() { return new File("/proc/self/fd").list().length; }
    public static void main(String[] args) throws Exception {
        supernodePort = Integer.parseInt(args[1]);
        ClassLoader parent = new ClassLoader(VpnEngine.class.getClassLoader().getParent()) {
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (name.equals(VpnEngine.class.getName())) return VpnEngine.class;
                if (name.equals(VpnHost.class.getName())) return VpnHost.class;
                throw new ClassNotFoundException(name);
            }
        };
        DexClassLoader loader = new DexClassLoader(args[0]+"/plugin.jar", args[0], args[0], parent);
        engineClass = loader.loadClass("xyz.liusui.maser.plugins.n2n.N2nEngine");
        check(engineClass.getClassLoader() == loader, "isolated plugin loader");
        VpnEngine e = engine();
        check("n2n".equals(e.selfTest()), "actual JNI selfTest");
        e.stop(); e.stop();
        int before = fds();
        for (String cipher : new String[]{"AES-CBC", "ChaCha20", "Speck", "Twofish"}) {
            for (boolean header : new boolean[]{false, true}) {
                Host h = new Host();
                e.start(h, config(cipher, header, 1));
                check(h.connected.await(15, TimeUnit.SECONDS), "dynamic connection " + cipher + "/" + header + ":" + h.error);
                check(h.address != null && !h.address.equals("0.0.0.0"), "assigned IPv4");
                VpnEngine second = engine();
                boolean rejected = false;
                try { second.start(new Host(), config(cipher, header, 1)); } catch (IllegalStateException expected) { rejected = true; }
                check(rejected, "reject overlapping global engine");
                second.stop();
                long start = System.nanoTime();
                e.stop(); e.stop();
                check(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start) < 5000, "bounded stop");
                h.close();
                System.out.println("PASS dynamic " + cipher + " header=" + header + " ip=" + h.address);
            }
        }
        Host h = new Host();
        e.start(h, config("AES-CBC", false, 0));
        check(h.connected.await(15, TimeUnit.SECONDS), "static connected");
        check("10.77.0.20".equals(h.address), "static IP");
        e.stop(); h.close();
        for (int kind=0; kind<4; kind++) {
            h = new Host(); h.denyProtect=kind==0; h.throwProtect=kind==1; h.denyTun=kind==2; h.throwTun=kind==3;
            e.start(h, config("AES-CBC", false, 1));
            check(h.failed.await(15, TimeUnit.SECONDS), "failure callback " + kind);
            check(h.connected.getCount() == 1, "no false connected");
            e.stop(); h.close();
        }
        h = new Host();
        e.start(h, config("AES-CBC", false, 1).replace(":" + supernodePort, ":" + (supernodePort + 1)));
        Thread.sleep(100);
        long stop = System.nanoTime(); e.stop(); h.close();
        check(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-stop) < 5000, "stop during bootstrap");
        for (String bad : new String[]{config("bad",false,1), config("AES-CBC",false,1).replace("255.255.255.0","255.0.255.0"), config("AES-CBC",false,1).replace("255.255.255.0","255.255.255.0."), config("AES-CBC",false,1).replace(":"+supernodePort,":99999")}) {
            boolean rejected=false;
            try { e.start(new Host(),bad); } catch (IllegalArgumentException expected) { rejected=true; }
            check(rejected,"reject malformed config");
        }
        check(fds() <= before+2, "fd leak: " + before + " -> " + fds());
        System.out.println("PASS isolated DEX/JNI, native selfTest, 8 dynamic configurations, static TUN, singleton, failures, bootstrap stop, invalid config, FD cleanup " + before + " -> " + fds());
    }
}
