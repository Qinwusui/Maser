package xyz.liusui.maser.tailcat;

import android.os.ParcelFileDescriptor;
import android.util.Base64;
import org.json.*;
import tailcatengine.Engine;
import tailcatengine.Tailcatengine;
import xyz.liusui.maser.vpn.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** One isolated native engine and signaling session per host connection. */
public final class TailcatPlugin implements VpnEngine {
    private Session session;

    @Override public String selfTest() {
        Engine probe = null;
        try {
            probe = Tailcatengine.newDefaultEngineWithIdentity("100.64.0.1", "self-test",
                    "CQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", "", "", "");
            String metrics = probe.peerMetricsJSON();
            if (metrics != null && !"null".equals(metrics.trim())) new JSONArray(metrics);
            return "tailcat";
        } catch (Exception | LinkageError failure) {
            throw new IllegalStateException("TAILCAT_NATIVE_SELF_TEST");
        } finally { if (probe != null) probe.stop(); }
    }

    @Override public synchronized void start(VpnHost host, String configJson) throws Exception {
        stop();
        Session next = null;
        try { next = new Session(host, new JSONObject(configJson)); next.start(); session = next; }
        catch (Exception | LinkageError failure) {
            if(next!=null)next.stop(); host.failed("TAILCAT_START_FAILED");
            throw new IllegalStateException("TAILCAT_START_FAILED");
        }
    }
    @Override public synchronized void stop() {
        Session previous = session; session = null;
        if (previous != null) previous.stop();
    }

    private static String required(JSONObject o, String name) throws JSONException {
        String value = o.getString(name);
        if (value.isEmpty() || value.length() > 4096 || value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0)
            throw new JSONException("invalid " + name);
        return value;
    }
    private static String key(JSONObject o, String name) throws JSONException {
        String s = required(o, name);
        try { if (Base64.decode(s, Base64.DEFAULT).length == 32) return s; }
        catch (IllegalArgumentException ignored) { }
        throw new JSONException("invalid key");
    }
    private static String ipv4(String s) throws JSONException {
        String[] parts = s.split("\\.", -1);
        if (parts.length != 4) throw new JSONException("invalid IPv4");
        for (String part : parts) try {
            int v = Integer.parseInt(part);
            if (v < 0 || v > 255 || !Integer.toString(v).equals(part)) throw new NumberFormatException();
        } catch (NumberFormatException e) { throw new JSONException("invalid IPv4"); }
        return s;
    }
    static String endpoint(String value) {
        try {
            if (value.length() > 128) return null;
            int colon = value.lastIndexOf(':'); if (colon < 1) return null;
            int port = Integer.parseInt(value.substring(colon + 1)); if (port < 1 || port > 65535) return null;
            String ip = value.substring(0, colon);
            // Literal addresses only: never let a signaling peer trigger a DNS lookup.
            if (ip.startsWith("[") && ip.endsWith("]")) {
                ip = ip.substring(1, ip.length()-1);
                if (!ip.matches("[0-9a-fA-F:.]+") || ip.indexOf(':') < 0) return null;
            } else ipv4(ip);
            InetAddress address = InetAddress.getByName(ip);
            if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isMulticastAddress()
                    || address.isLinkLocalAddress() || ip.equals("255.255.255.255")) return null;
            return value;
        } catch (Exception ignored) { return null; }
    }
    private static final class Peer {
        final String id, ip, publicKey, session, generation;
        final long expires;
        final boolean host;
        Peer(JSONObject o) throws JSONException {
            id = required(o,"peerId"); ip = ipv4(required(o,"virtualIp")); publicKey = key(o,"publicKey");
            session = required(o,"sessionId"); generation = required(o,"generation");
            expires = o.getLong("expiresAt"); host = o.getBoolean("isHost");
        }
        boolean same(Peer p) { return ip.equals(p.ip) && publicKey.equals(p.publicKey)
                && session.equals(p.session) && generation.equals(p.generation); }
    }
    private static final class Session {
        final VpnHost host;
        final JSONObject config;
        final String id, room, ip, publicKey, privateKey, token, stun;
        final URI signal;
        final int mtu;
        final ScheduledExecutorService control = Executors.newSingleThreadScheduledExecutor(r -> new Thread(r,"tailcat-control"));
        final ExecutorService direct = Executors.newFixedThreadPool(8, r -> new Thread(r,"tailcat-direct"));
        final Map<String,Peer> peers = new HashMap<>();
        final Map<String,Attempt> attempts = new HashMap<>();
        volatile boolean closed;
        volatile SignalSocket socket;
        volatile boolean online;
        long snapshotAt;
        boolean relayOnly, announced;
        String hostIp;
        Engine engine;
        Thread reader;
        Session(VpnHost host, JSONObject config) throws Exception {
            this.host=host; this.config=config;
            id=required(config,"peerId"); room=required(config,"roomId"); ip=ipv4(required(config,"virtualIp"));
            publicKey=key(config,"publicKey"); privateKey=key(config,"privateKey"); token=required(config,"token");
            stun=config.optString("stunAddress",""); hostIp=ipv4(required(config,"hostIp"));
            signal=new URI(required(config,"signalUrl"));
            if (!"wss".equalsIgnoreCase(signal.getScheme()) || signal.getHost()==null
                    || signal.getUserInfo()!=null || signal.getFragment()!=null) throw new JSONException("invalid signal URL");
            mtu=config.getInt("mtu"); if (mtu<576 || mtu>9000) throw new JSONException("invalid mtu");
            relayOnly=config.getBoolean("relayOnly");
        }
        void start() throws Exception {
            engine=Tailcatengine.newDefaultEngineWithIdentity(ip,id,publicKey,required(config,"derpAddress"),stun,token);
            engine.setSocketProtector(fd -> fd>=0 && fd<=Integer.MAX_VALUE && host.protect((int)fd));
            engine.joinRoom(room,token,hostIp);
            engine.setRoomRelayOnly(room,relayOnly);
            // Native Start duplicates the supplied fd. Close our original on every exit path.
            int fd=host.establish(ip,32,mtu,new String[]{ip.substring(0,ip.lastIndexOf('.'))+".0/24","255.255.255.255/32","224.0.0.0/4"});
            if (fd<0) throw new IllegalStateException("tun");
            try (ParcelFileDescriptor tun=ParcelFileDescriptor.adoptFd(fd)) { engine.start(tun.getFd()); }
            control.submit(() -> { try { snapshot(config,false); } catch (Exception e) { throw new IllegalStateException(e); } }).get();
            control.scheduleAtFixedRate(() -> {
                try { tick(); } catch (Exception e) { SignalSocket s=socket; if(s!=null)s.close(); }
            },1,1,TimeUnit.SECONDS);
            reader=new Thread(this::signalLoop,"tailcat-signal"); reader.start();
        }
        void signalLoop() {
            int delay=1;
            while (!closed) {
                SignalSocket connection=new SignalSocket(); socket=connection;
                try {
                    if(closed) break;
                    connection.connect(signal,token,host);
                    control.submit(() -> { online=true; snapshotAt=System.currentTimeMillis(); }).get();
                    connection.send("{\"type\":\"heartbeat\"}");
                    while(!closed) {
                        JSONObject message=new JSONObject(connection.receive());
                        control.submit(() -> {
                            if(closed) return;
                            try { message(message); } catch(Exception e) { throw new IllegalStateException("signal"); }
                        }).get();
                        delay=1;
                    }
                } catch(Exception ignored) {
                    if(!closed) try { control.submit(() -> {
                        online=false; announced=false; cancelAttempts(); if(!closed)host.reconnecting();
                    }).get(); } catch(Exception stopping) { }
                } finally { connection.close(); if(socket==connection)socket=null; }
                if(!closed) try { Thread.sleep(delay*1000L); delay=Math.min(15,delay*2); }
                catch(InterruptedException stopped) { Thread.currentThread().interrupt(); break; }
            }
        }
        void message(JSONObject o) throws Exception {
            switch(o.getString("type")) {
                case "snapshot": snapshot(o,true); break;
                case "candidate":
                    if (!online || relayOnly || !id.equals(o.optString("to"))) return;
                    Attempt a=attempts.get(o.optString("from"));
                    String candidate=endpoint(o.optString("endpoint"));
                    if(a!=null && candidate!=null) a.add(candidate);
                    break;
                case "closed":
                    // Revoke immediately; do not reconnect with a revoked credential.
                    terminate("TAILCAT_SESSION_CLOSED"); break;
                default: break;
            }
        }
        void snapshot(JSONObject o, boolean live) throws Exception {
            JSONArray array=o.getJSONArray("peers");
            if(array.length()>256) throw new JSONException("too many peers");
            Map<String,Peer> next=new HashMap<>(); Set<String> ips=new HashSet<>();
            long now=System.currentTimeMillis();
            for(int i=0;i<array.length();i++) {
                Peer p=new Peer(array.getJSONObject(i));
                if(p.id.equals(id) && (!p.ip.equals(ip) || !p.publicKey.equals(publicKey))) throw new JSONException("local identity");
                if(next.containsKey(p.id) || !ips.add(p.ip) || (!p.id.equals(id) && p.ip.equals(ip))) throw new JSONException("duplicate peer");
                if(p.expires>now) next.put(p.id,p);
            }
            if(!next.containsKey(id)) throw new JSONException("missing local authorization");
            String newHost=ipv4(required(o,"hostIp"));
            boolean policy=o.getBoolean("relayOnly");
            if(!hostIp.equals(newHost)) { cancelAttempts(); engine.joinRoom(room,token,newHost); hostIp=newHost; }
            engine.setRoomRelayOnly(room,policy); relayOnly=policy;
            if(policy)cancelAttempts();
            for(Peer p:new ArrayList<>(peers.values())) {
                Peer replacement=next.get(p.id);
                if(replacement==null || !p.same(replacement))remove(p);
            }
            peers.clear(); peers.putAll(next);
            for(Peer p:peers.values()) {
                engine.upsertAuthorizedPeer(p.id,p.ip,"",p.publicKey,p.host,p.session,p.expires,p.generation);
            }
            for(Peer p:peers.values()) {
                if(p.id.equals(id))continue;
                if(live && online && !relayOnly) {
                    Attempt a=attempts.get(p.id);
                    if(a==null) { a=new Attempt(p); attempts.put(p.id,a); a.prepare(); }
                    else a.advertise();
                }
            }
            if(live) { snapshotAt=now; if(!announced){announced=true;host.connected(ip);} }
        }
        void remove(Peer p) {
            Attempt a=attempts.remove(p.id); if(a!=null)a.cancel();
            engine.removePeer(p.id,p.ip);
        }
        void cancelAttempts() { for(Attempt a:attempts.values())a.cancel(); attempts.clear(); }
        void terminate(String code) throws Exception {
            closed=true; online=false; cancelAttempts(); peers.clear();
            SignalSocket s=socket;if(s!=null)s.close();
            try {engine.leaveRoom();} catch(Exception ignored) { }
            engine.stop();
            direct.shutdownNow();control.shutdown();host.failed(code);
        }
        long heartbeatAt;
        void tick() throws Exception {
            if(closed)return;
            long now=System.currentTimeMillis();
            Peer self=peers.get(id);
            if(self==null || self.expires<=now){terminate("TAILCAT_LEASE_EXPIRED");return;}
            for(Peer p:new ArrayList<>(peers.values()))if(p.expires<=now){remove(p);peers.remove(p.id);}
            SignalSocket s=socket;
            if(online && s!=null) {
                if(now-snapshotAt>45000){s.close();return;}
                if(now-heartbeatAt>=15000){s.send("{\"type\":\"heartbeat\"}");heartbeatAt=now;}
                for(Attempt a:new ArrayList<>(attempts.values())) {
                    String state=engine.directPathState(a.peer.id);
                    if("failed".equals(state) || now-a.createdAt>25000 && !"established".equals(state)) {
                        attempts.remove(a.peer.id);a.cancel();
                    }
                }
                if(!relayOnly)for(Peer p:peers.values())if(!p.id.equals(id) && !attempts.containsKey(p.id)){
                    Attempt a=new Attempt(p);attempts.put(p.id,a);a.prepare();
                }
            }
        }
        void stop() {
            closed=true; online=false;
            SignalSocket s=socket;if(s!=null)s.close();
            if(reader!=null)reader.interrupt();
            try { if(!control.isShutdown())control.submit(this::cancelAttempts).get(); }catch(Exception ignored){}
            control.shutdownNow();direct.shutdownNow();
            // Stop interrupts native handshakes and closes the duplicate TUN before joining workers.
            if(engine!=null)engine.stop();
            join(reader); await(control);await(direct);
        }
        static void join(Thread t) {
            if(t==null || t==Thread.currentThread())return;
            boolean interrupted=false;
            for(;;)try{t.join();break;}catch(InterruptedException e){interrupted=true;}
            if(interrupted)Thread.currentThread().interrupt();
        }
        static void await(ExecutorService e) {
            boolean interrupted=Thread.interrupted();
            for(;;)try{if(e.awaitTermination(1,TimeUnit.SECONDS))break;}catch(InterruptedException x){interrupted=true;}
            if(interrupted)Thread.currentThread().interrupt();
        }
        final class Attempt {
            final Peer peer;
            final long createdAt=System.currentTimeMillis();
            final Set<String> candidates=new LinkedHashSet<>();
            final List<String> local=new ArrayList<>();
            boolean cancelled,ready,checking,checkScheduled;
            Attempt(Peer p){peer=p;}
            synchronized void prepare(){
                direct.execute(() -> {
                    try {
                        String bound;
                        synchronized(this) {
                            if(cancelled || closed)return;
                            bound=engine.prepareDirectPath(peer.id,room,privateKey,publicKey,peer.publicKey,"0.0.0.0:0",30000);
                        }
                        int port=Integer.parseInt(bound.substring(bound.lastIndexOf(':')+1));
                        Enumeration<NetworkInterface> nets=NetworkInterface.getNetworkInterfaces();
                        while(nets!=null && nets.hasMoreElements()) {
                            Enumeration<InetAddress> addresses=nets.nextElement().getInetAddresses();
                            while(addresses.hasMoreElements()) {
                                InetAddress a=addresses.nextElement();
                                if(!(a instanceof Inet4Address) || a.getHostAddress().equals(ip))continue;
                                String candidate=endpoint(a.getHostAddress()+":"+port);
                                synchronized(this){if(candidate!=null && local.size()<7)local.add(candidate);}
                            }
                        }
                        synchronized(this){if(cancelled || closed)return;}
                        if(!stun.isEmpty())try {
                            String discovered=endpoint(engine.discoverDirectPathEndpoint(peer.id,stun,2000));
                            synchronized(this){if(discovered!=null && !cancelled)local.add(discovered);}
                        }catch(Exception ignored){}
                        synchronized(this){if(cancelled || closed)return;ready=true;advertise();queueCheck();}
                    }catch(Exception ignored){retire();}
                });
            }
            synchronized void advertise(){
                if(cancelled || !ready || closed)return;
                SignalSocket s=socket;if(s==null)return;
                for(String candidate:local)try {
                    s.send(new JSONObject().put("type","candidate").put("to",peer.id).put("endpoint",candidate).toString());
                }catch(Exception e){s.close();break;}
            }
            synchronized void add(String endpoint){
                if(cancelled || candidates.size()>=8)return;
                candidates.add(endpoint);queueCheck();
            }
            synchronized void queueCheck(){
                if(cancelled || closed || !ready || checking || checkScheduled || candidates.isEmpty())return;
                checkScheduled=true;
                // Batch the LAN and STUN messages before the native API consumes its candidate set.
                control.schedule(this::check,350,TimeUnit.MILLISECONDS);
            }
            synchronized void check(){
                if(cancelled || closed || !ready || checking || candidates.isEmpty())return;
                checking=true;
                direct.execute(() -> {
                    try {
                        synchronized(this){if(cancelled || closed)return;for(String c:candidates)engine.addDirectPathCandidate(peer.id,c);}
                        engine.checkDirectPath(peer.id,id.compareTo(peer.id)<0,8000);
                    }catch(Exception ignored){retire();}
                });
            }
            void retire(){
                try{control.execute(() -> {
                    if(attempts.get(peer.id)==this){attempts.remove(peer.id);cancel();}
                });}catch(RejectedExecutionException ignored){}
            }
            synchronized void cancel(){cancelled=true;engine.cancelDirectPath(peer.id);}
        }
    }
}
