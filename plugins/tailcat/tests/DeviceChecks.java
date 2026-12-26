package xyz.liusui.maser.tailcat.tests;

import dalvik.system.DexClassLoader;
import android.os.ParcelFileDescriptor;
import android.system.Os;
import android.system.OsConstants;
import org.json.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import xyz.liusui.maser.vpn.*;

/** Runs with app_process; plugin remains a separate dex with host-owned SPI. */
public final class DeviceChecks {
    static ClassLoader loader;
    static int checks;
    static Object call(Object o,String name,Class<?>[] args,Object... values)throws Exception{
        Method m=o.getClass().getDeclaredMethod(name,args);m.setAccessible(true);
        try{return m.invoke(o,values);}catch(InvocationTargetException e){throw (Exception)e.getCause();}
    }
    static Object field(Object o,String name)throws Exception{
        Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
    }
    static void set(Object o,String name,Object v)throws Exception{
        Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.set(o,v);
    }
    static void check(boolean b,String message){if(!b)throw new AssertionError(message);checks++;}
    static JSONObject peer(String id,String ip,long expires)throws Exception{
        return new JSONObject().put("peerId",id).put("virtualIp",ip)
            .put("publicKey","CQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=").put("sessionId","s-"+id)
            .put("generation","g-"+id).put("isHost",id.equals("local")).put("expiresAt",expires);
    }
    static JSONObject config()throws Exception{
        return new JSONObject().put("peerId","local").put("roomId","r").put("virtualIp","10.147.0.1")
            .put("hostIp","10.147.0.1").put("publicKey","CQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
            .put("privateKey","CQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
            .put("token","test-token").put("derpAddress","127.0.0.1:9")
            .put("stunAddress","").put("signalUrl","wss://127.0.0.1:9/api/v1/vpn/signal")
            .put("mtu",1280).put("relayOnly",true).put("peers",new JSONArray()
                .put(peer("local","10.147.0.1",System.currentTimeMillis()+60000))
                .put(peer("remote","10.147.0.2",System.currentTimeMillis()+60000)));
    }
    static final class Host implements VpnHost {
        volatile int protects,establishes,failed,connected;
        ParcelFileDescriptor partner;
        public boolean protect(int fd){protects++;return fd>=0;}
        public int establish(String ip,int prefix,int mtu,String[] routes){
            establishes++;
            check(Arrays.asList(routes).contains("10.147.0.0/24"),"room route");
            try{
                FileDescriptor a=new FileDescriptor(),b=new FileDescriptor();
                Os.socketpair(OsConstants.AF_UNIX,OsConstants.SOCK_DGRAM,0,a,b);
                ParcelFileDescriptor owned=ParcelFileDescriptor.dup(a);partner=ParcelFileDescriptor.dup(b);
                Os.close(a);Os.close(b);return owned.detachFd();
            }catch(Exception e){throw new IllegalStateException(e);}
        }
        public void connected(String ip){connected++;}
        public void reconnecting(){}
        public void failed(String code){failed++;}
    }
    public static void main(String[] args) {
        try { run(args[0]); System.exit(0); }
        catch(Throwable failure) {
            try(PrintWriter result=new PrintWriter(args[0]+"/result.txt")){failure.printStackTrace(result);}catch(Exception ignored){}
            System.exit(1);
        }
    }
    static void run(String root)throws Exception{
        loader=new DexClassLoader(root+"/plugin.jar",root,root+"/lib",DeviceChecks.class.getClassLoader());
        VpnEngine plugin=(VpnEngine)loader.loadClass("xyz.liusui.maser.tailcat.TailcatPlugin").getDeclaredConstructor().newInstance();
        check(plugin.selfTest().equals("tailcat"),"actual JNI create/metrics/stop");
        check(plugin.selfTest().equals("tailcat"),"repeat JNI selftest");
        Host host=new Host();
        plugin.start(host,config().toString());
        Object session=field(plugin,"session");
        Object engine=field(session,"engine");
        String metrics=(String)call(engine,"peerMetricsJSON",new Class<?>[0]);
        check(new JSONArray(metrics).length()==1,"native authorized remote peer");
        ScheduledExecutorService control=(ScheduledExecutorService)field(session,"control");
        control.submit(()->{try{
            JSONObject renewed=config();
            renewed.getJSONArray("peers").getJSONObject(1).put("expiresAt",System.currentTimeMillis()+120000);
            call(session,"snapshot",new Class<?>[]{JSONObject.class,boolean.class},renewed,false);
            check(((Map<?,?>)field(session,"peers")).size()==2,"snapshot renewal preserves self authorization");
            JSONObject removed=config().put("peers",new JSONArray().put(peer("local","10.147.0.1",System.currentTimeMillis()+60000)));
            call(session,"snapshot",new Class<?>[]{JSONObject.class,boolean.class},removed,false);
            check(new JSONArray((String)call(engine,"peerMetricsJSON",new Class<?>[0])).length()==0,"snapshot removes native peer");
            JSONObject replacement=config(); replacement.getJSONArray("peers").getJSONObject(1).put("generation","new-generation");
            call(session,"snapshot",new Class<?>[]{JSONObject.class,boolean.class},replacement,false);
            check(new JSONArray((String)call(engine,"peerMetricsJSON",new Class<?>[0])).length()==1,"session generation replacement");
            JSONObject expired=config(); expired.getJSONArray("peers").getJSONObject(1).put("expiresAt",1);
            call(session,"snapshot",new Class<?>[]{JSONObject.class,boolean.class},expired,false);
            check(new JSONArray((String)call(engine,"peerMetricsJSON",new Class<?>[0])).length()==0,"expired peer rejected");
        }catch(Exception e){throw new RuntimeException(e);}}).get();
        plugin.stop();plugin.stop();host.partner.close();
        check(((ExecutorService)field(session,"direct")).isTerminated(),"direct workers joined");
        check(control.isTerminated(),"control worker joined");
        check(!((Thread)field(session,"reader")).isAlive(),"signaling worker joined");
        check(host.establishes==1,"single TUN establishment");
        // Verify revocation with another actual native start, without needing an external server.
        plugin.start(host,config().toString());
        Object revoked=field(plugin,"session");
        ((ExecutorService)field(revoked,"control")).submit(()->{try{
            call(revoked,"message",new Class<?>[]{JSONObject.class},new JSONObject().put("type","closed"));
        }catch(Exception e){throw new RuntimeException(e);}}).get();
        plugin.stop();host.partner.close();check(host.failed==1,"revocation reports one fixed diagnostic");
        directChecks();
        wssChecks(root);
        websocketChecks();
        try(PrintWriter result=new PrintWriter(root+"/result.txt")){result.println("TAILCAT_DEVICE_CHECKS_PASS "+checks);}
    }

    static String b64(String hex) {
        byte[] bytes=new byte[hex.length()/2];
        for(int i=0;i<bytes.length;i++)bytes[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);
        return android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP);
    }
    static void control(Object session, Callable<Void> task)throws Exception {
        ((ExecutorService)field(session,"control")).submit(task).get();
    }
    static void directChecks()throws Exception {
        // RFC7748 interoperability test identities; never production credentials.
        String ap=b64("8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a");
        String as=b64("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a");
        String bp=b64("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f");
        String bs=b64("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb");
        JSONArray peers=new JSONArray().put(peer("a","10.147.0.1",System.currentTimeMillis()+60000).put("publicKey",ap))
            .put(peer("b","10.147.0.2",System.currentTimeMillis()+60000).put("publicKey",bp));
        JSONObject ac=config().put("peerId","a").put("publicKey",ap).put("privateKey",as).put("relayOnly",false).put("peers",peers);
        JSONObject bc=config().put("peerId","b").put("virtualIp","10.147.0.2").put("publicKey",bp).put("privateKey",bs).put("relayOnly",false).put("peers",peers);
        Class<?> type=loader.loadClass("xyz.liusui.maser.tailcat.TailcatPlugin");
        VpnEngine a=(VpnEngine)type.getDeclaredConstructor().newInstance(),b=(VpnEngine)type.getDeclaredConstructor().newInstance();
        Host ah=new Host(),bh=new Host();
        try {
            a.start(ah,ac.toString());b.start(bh,bc.toString());
            Object sa=field(a,"session"),sb=field(b,"session");
            // Silence the deliberately unavailable WSS dialer, then deliver the same ordered messages on control.
            for(Object session:new Object[]{sa,sb}) {
                set(session,"closed",true);
                Thread reader=(Thread)field(session,"reader");reader.interrupt();
                Object socket=field(session,"socket");if(socket!=null)call(socket,"close",new Class<?>[0]);
                reader.join(2000);
                check(!reader.isAlive(),"offline signaling reader stopped for coordinator fixture");
                set(session,"closed",false);set(session,"online",true);
            }
            control(sa,()->{call(sa,"snapshot",new Class<?>[]{JSONObject.class,boolean.class},ac,true);return null;});
            control(sb,()->{call(sb,"snapshot",new Class<?>[]{JSONObject.class,boolean.class},bc,true);return null;});
            Object aa=((Map<?,?>)field(sa,"attempts")).get("b"),ba=((Map<?,?>)field(sb,"attempts")).get("a");
            List<String> al=new ArrayList<>(),bl=new ArrayList<>();
            long limit=System.currentTimeMillis()+5000;
            while(System.currentTimeMillis()<limit) {
                synchronized(aa){if((boolean)field(aa,"ready"))al=new ArrayList<>((List<String>)field(aa,"local"));}
                synchronized(ba){if((boolean)field(ba,"ready"))bl=new ArrayList<>((List<String>)field(ba,"local"));}
                if((boolean)field(aa,"ready")&&(boolean)field(ba,"ready"))break;Thread.sleep(20);
            }
            check((boolean)field(aa,"ready")&&(boolean)field(ba,"ready"),"both protected candidate sockets prepared");
            // The headless emulator can have no non-loopback interface. Inject loopback at the
            // internal coordinator boundary only; public candidate validation is tested separately.
            if(al.isEmpty()||bl.isEmpty()) {
                String aBound=(String)call(field(sa,"engine"),"directPathEndpoint",new Class<?>[]{String.class},"b");
                String bBound=(String)call(field(sb,"engine"),"directPathEndpoint",new Class<?>[]{String.class},"a");
                String aLoop="127.0.0.1"+aBound.substring(aBound.lastIndexOf(':'));
                String bLoop="127.0.0.1"+bBound.substring(bBound.lastIndexOf(':'));
                call(aa,"add",new Class<?>[]{String.class},bLoop);
                call(ba,"add",new Class<?>[]{String.class},aLoop);
            } else {
                for(String endpoint:al) {
                    JSONObject candidate=new JSONObject().put("type","candidate").put("from","a").put("to","b").put("endpoint",endpoint);
                    control(sb,()->{call(sb,"message",new Class<?>[]{JSONObject.class},candidate);return null;});
                }
                for(String endpoint:bl) {
                    JSONObject candidate=new JSONObject().put("type","candidate").put("from","b").put("to","a").put("endpoint",endpoint);
                    control(sa,()->{call(sa,"message",new Class<?>[]{JSONObject.class},candidate);return null;});
                }
            }
            Object ae=field(sa,"engine"),be=field(sb,"engine");
            limit=System.currentTimeMillis()+10000;
            String ast="",bst="";
            while(System.currentTimeMillis()<limit) {
                ast=(String)call(ae,"directPathState",new Class<?>[]{String.class},"b");
                bst=(String)call(be,"directPathState",new Class<?>[]{String.class},"a");
                if(ast.equals("established")&&bst.equals("established"))break;Thread.sleep(20);
            }
            check(ast.equals("established")&&bst.equals("established"),"actual native authenticated direct path: "+ast+"/"+bst);
            ac.put("relayOnly",true);
            control(sa,()->{call(sa,"snapshot",new Class<?>[]{JSONObject.class,boolean.class},ac,true);return null;});
            check("".equals(call(ae,"directPathState",new Class<?>[]{String.class},"b")),"relayOnly removes direct leg");
            check(((Map<?,?>)field(sa,"attempts")).isEmpty(),"relayOnly stops candidates");
            check(new JSONArray((String)call(ae,"peerMetricsJSON",new Class<?>[0])).length()==1,"DERP peer route retained");
            check(ah.protects>0&&bh.protects>0,"native sockets invoke host protector");
        } finally {a.stop();b.stop();if(ah.partner!=null)ah.partner.close();if(bh.partner!=null)bh.partner.close();}
    }


    static void serverFrame(OutputStream out,String text)throws Exception {
        byte[] bytes=text.getBytes("UTF-8");out.write(129);
        if(bytes.length<126)out.write(bytes.length);else{out.write(126);out.write(bytes.length>>>8);out.write(bytes.length);}
        out.write(bytes);out.flush();
    }
    static String clientFrame(InputStream in)throws Exception {
        int opcode=in.read(),size=in.read();
        if(opcode!=129 || (size&128)==0)throw new IOException("client frame must be masked text");
        int n=size&127;if(n==126)n=(in.read()<<8)|in.read();
        byte[] mask=new byte[4],payload=new byte[n];
        new DataInputStream(in).readFully(mask);new DataInputStream(in).readFully(payload);
        for(int i=0;i<n;i++)payload[i]^=mask[i&3];return new String(payload,"UTF-8");
    }
    static void wssChecks(String root)throws Exception {
        java.security.KeyStore store=java.security.KeyStore.getInstance("PKCS12");
        try(InputStream in=new FileInputStream(root+"/test-tls.p12")){store.load(in,"tailcat-test".toCharArray());}
        javax.net.ssl.KeyManagerFactory km=javax.net.ssl.KeyManagerFactory.getInstance(javax.net.ssl.KeyManagerFactory.getDefaultAlgorithm());
        km.init(store,"tailcat-test".toCharArray());
        javax.net.ssl.TrustManagerFactory tm=javax.net.ssl.TrustManagerFactory.getInstance(javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm());tm.init(store);
        javax.net.ssl.SSLContext context=javax.net.ssl.SSLContext.getInstance("TLS");context.init(km.getKeyManagers(),tm.getTrustManagers(),null);
        javax.net.ssl.SSLContext previous=javax.net.ssl.SSLContext.getDefault();javax.net.ssl.SSLContext.setDefault(context);
        javax.net.ssl.SSLServerSocket server=(javax.net.ssl.SSLServerSocket)context.getServerSocketFactory()
            .createServerSocket(0,1,java.net.InetAddress.getByName("127.0.0.1"));
        server.setSoTimeout(5000);
        ExecutorService worker=Executors.newSingleThreadExecutor();CountDownLatch close=new CountDownLatch(1),renewed=new CountDownLatch(1);
        JSONObject config=config().put("signalUrl","wss://127.0.0.1:"+server.getLocalPort()+"/api/v1/vpn/signal?test=1");
        long renewedExpiry=System.currentTimeMillis()+120000;
        Future<?> exchange=worker.submit(()->{try(javax.net.ssl.SSLSocket socket=(javax.net.ssl.SSLSocket)server.accept()) {
            socket.setSoTimeout(5000);InputStream in=socket.getInputStream();OutputStream out=socket.getOutputStream();
            ByteArrayOutputStream header=new ByteArrayOutputStream();int state=0;
            while(state!=4){int c=in.read();if(c<0)throw new EOFException();header.write(c);state=(state==0||state==2)?(c==13?state+1:0):(c==10?state+1:0);}
            String request=header.toString("US-ASCII");
            check(request.startsWith("GET /api/v1/vpn/signal?test=1 HTTP/1.1"),"WSS path and query");
            check(request.contains("Authorization: Bearer test-token\r\n"),"scoped WSS bearer header");
            String key=null;for(String line:request.split("\r\n"))if(line.startsWith("Sec-WebSocket-Key:"))key=line.substring(line.indexOf(':')+1).trim();
            String accept=android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-1")
                .digest((key+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes("US-ASCII")),android.util.Base64.NO_WRAP);
            out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "+accept+"\r\n\r\n").getBytes("US-ASCII"));out.flush();
            check(new JSONObject(clientFrame(in)).getString("type").equals("heartbeat"),"initial lease heartbeat over real WSS");
            JSONObject snapshot=new JSONObject().put("type","snapshot").put("hostIp","10.147.0.1").put("relayOnly",true)
                .put("peers",new JSONArray().put(peer("local","10.147.0.1",renewedExpiry)).put(peer("remote","10.147.0.2",renewedExpiry)));
            serverFrame(out,snapshot.toString());
            check(new JSONObject(clientFrame(in)).getString("type").equals("heartbeat"),"scheduled lease heartbeat over real WSS");
            renewed.countDown();if(!close.await(5,TimeUnit.SECONDS))throw new IOException("fixture close timeout");
            serverFrame(out,"{\"type\":\"closed\"}");
        }catch(Exception e){throw new RuntimeException(e);}});
        VpnEngine plugin=(VpnEngine)loader.loadClass("xyz.liusui.maser.tailcat.TailcatPlugin").getDeclaredConstructor().newInstance();Host host=new Host();
        try {
            plugin.start(host,config.toString());check(renewed.await(5,TimeUnit.SECONDS),"WSS snapshot delivered");
            Object session=field(plugin,"session");
            control(session,()->{Object self=((Map<?,?>)field(session,"peers")).get("local");check((long)field(self,"expires")==renewedExpiry,"WSS snapshot renews native authorization input");return null;});
            check(host.connected==1 && host.protects>0,"WSS connects through protected platform TLS socket");
            close.countDown();exchange.get(5,TimeUnit.SECONDS);
            long limit=System.currentTimeMillis()+5000;while(host.failed==0&&System.currentTimeMillis()<limit)Thread.sleep(20);
            check(host.failed==1,"WSS revocation stops the actual engine");
        } finally {close.countDown();plugin.stop();if(host.partner!=null)host.partner.close();server.close();worker.shutdownNow();javax.net.ssl.SSLContext.setDefault(previous);}
    }

    static void websocketChecks()throws Exception{
        Class<?> type=loader.loadClass("xyz.liusui.maser.tailcat.SignalSocket");
        Constructor<?> ctor=type.getDeclaredConstructor();ctor.setAccessible(true);
        Object socket=ctor.newInstance();
        // Fragmented text with interleaved ping; verify masked client pong.
        set(socket,"in",new ByteArrayInputStream(new byte[]{1,2,'o','k',(byte)137,1,'p',(byte)128,1,'!'}));
        ByteArrayOutputStream output=new ByteArrayOutputStream();set(socket,"out",output);
        check("ok!".equals(call(socket,"receive",new Class<?>[0])),"fragmented text with ping");
        byte[] pong=output.toByteArray();check((pong[0]&255)==138 && (pong[1]&128)!=0,"masked pong");
        set(socket,"in",new ByteArrayInputStream(new byte[]{(byte)129,(byte)128}));
        try{call(socket,"receive",new Class<?>[0]);throw new AssertionError("masked server frame");}catch(IOException expected){checks++;}
        set(socket,"in",new ByteArrayInputStream(new byte[]{(byte)129,2,(byte)192,(byte)128}));
        try{call(socket,"receive",new Class<?>[0]);throw new AssertionError("bad UTF8");}catch(IOException expected){checks++;}
        Class<?> plugin=loader.loadClass("xyz.liusui.maser.tailcat.TailcatPlugin");
        Method endpoint=plugin.getDeclaredMethod("endpoint",String.class);endpoint.setAccessible(true);
        for(String invalid:new String[]{"example.org:1","0.0.0.0:2","127.0.0.1:3","224.0.0.1:4","1.2.3.4:65536","[::]:5","[::1]:5"})
            check(endpoint.invoke(null,invalid)==null,"reject invalid endpoint");
        check("192.168.1.2:1234".equals(endpoint.invoke(null,"192.168.1.2:1234")),"LAN endpoint");
        call(socket,"close",new Class<?>[0]);
    }
}
