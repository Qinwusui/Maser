package xyz.liusui.maser.tailcat;

import android.os.ParcelFileDescriptor;
import xyz.liusui.maser.vpn.VpnHost;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.security.*;
import java.util.*;
import javax.net.ssl.*;

/** Small isolated RFC6455 client. Only platform TLS and Java classes cross its boundary. */
final class SignalSocket implements Closeable {
    private static final int LIMIT = 256 * 1024;
    private final Socket raw = new Socket();
    private volatile Socket tls;
    private InputStream in;
    private OutputStream out;
    private final SecureRandom random = new SecureRandom();

    void connect(URI uri, String token, VpnHost host) throws Exception {
        raw.bind(new InetSocketAddress(0));
        try (ParcelFileDescriptor fd = ParcelFileDescriptor.fromSocket(raw)) {
            if (!host.protect(fd.getFd())) throw new IOException("protect");
        }
        int port = uri.getPort() < 0 ? 443 : uri.getPort();
        raw.connect(new InetSocketAddress(uri.getHost(), port), 10000);
        raw.setSoTimeout(45000);
        SSLSocket ssl = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                .createSocket(raw, uri.getHost(), port, true);
        tls = ssl;
        SSLParameters params = ssl.getSSLParameters();
        params.setEndpointIdentificationAlgorithm("HTTPS");
        ssl.setSSLParameters(params);
        ssl.startHandshake();
        in = ssl.getInputStream();
        out = ssl.getOutputStream();
        byte[] nonce = new byte[16]; random.nextBytes(nonce);
        String key = android.util.Base64.encodeToString(nonce, android.util.Base64.NO_WRAP);
        String path = uri.getRawPath();
        if (path == null || path.isEmpty()) path = "/";
        if (uri.getRawQuery() != null) path += "?" + uri.getRawQuery();
        String hostname = uri.getHost().contains(":") ? "[" + uri.getHost() + "]" : uri.getHost();
        String authority = hostname + (port == 443 ? "" : ":" + port);
        out.write(("GET " + path + " HTTP/1.1\r\nHost: " + authority + "\r\nUpgrade: websocket\r\n"
                + "Connection: Upgrade\r\nSec-WebSocket-Key: " + key
                + "\r\nSec-WebSocket-Version: 13\r\nAuthorization: Bearer " + token + "\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        out.flush();
        String status = line();
        if (!status.startsWith("HTTP/1.1 101 ")) throw new IOException("upgrade");
        Map<String,String> headers = new HashMap<>();
        int size = status.length();
        for (;;) {
            String line = line(); size += line.length();
            if (size > 16384) throw new IOException("headers");
            if (line.isEmpty()) break;
            int split = line.indexOf(':');
            if (split <= 0) throw new IOException("header");
            headers.put(line.substring(0, split).toLowerCase(Locale.ROOT), line.substring(split + 1).trim());
        }
        String accept = android.util.Base64.encodeToString(MessageDigest.getInstance("SHA-1")
                .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)), android.util.Base64.NO_WRAP);
        if (!accept.equals(headers.get("sec-websocket-accept"))
                || !"websocket".equalsIgnoreCase(headers.get("upgrade"))
                || !Arrays.asList(headers.getOrDefault("connection", "").toLowerCase(Locale.ROOT).split("\\s*,\\s*")).contains("upgrade")
                || (headers.containsKey("sec-websocket-extensions") || headers.containsKey("sec-websocket-protocol"))) throw new IOException("upgrade");
    }

    private String line() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int n = 0; n < 8192; n++) {
            int c = read();
            if (c == '\r') { if (read() != '\n') throw new IOException("header"); return b.toString("US-ASCII"); }
            b.write(c);
        }
        throw new IOException("header");
    }
    private int read() throws IOException { int n = in.read(); if (n < 0) throw new EOFException(); return n; }
    private byte[] bytes(int n) throws IOException {
        byte[] b = new byte[n]; int offset = 0;
        while (offset < n) { int k = in.read(b, offset, n - offset); if (k < 0) throw new EOFException(); offset += k; }
        return b;
    }
    String receive() throws IOException {
        ByteArrayOutputStream message = new ByteArrayOutputStream();
        boolean fragmented = false;
        for (;;) {
            int a = read(), b = read(), opcode = a & 15;
            boolean fin = (a & 128) != 0;
            if ((a & 112) != 0 || (b & 128) != 0) throw new IOException("frame");
            long length = b & 127;
            if (length == 126) length = (read() << 8) | read();
            else if (length == 127) { length = 0; for (int j=0;j<8;j++) { int c=read(); if (j==0 && c!=0) throw new IOException("length"); length=(length<<8)|c; } }
            if (length < 0 || length > LIMIT || message.size() + length > LIMIT) throw new IOException("length");
            if (opcode >= 8 && (!fin || length > 125)) throw new IOException("control");
            byte[] data = bytes((int) length);
            if (opcode == 8) throw new EOFException();
            if (opcode == 9) { sendFrame(10, data); continue; }
            if (opcode == 10) continue;
            if (opcode != (fragmented ? 0 : 1)) throw new IOException("opcode");
            message.write(data, 0, data.length);
            if (fin) return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(message.toByteArray())).toString();
            fragmented = true;
        }
    }
    synchronized void send(String json) throws IOException { sendFrame(1, json.getBytes(StandardCharsets.UTF_8)); }
    private synchronized void sendFrame(int opcode, byte[] data) throws IOException {
        if (out == null) throw new IOException("closed");
        out.write(128 | opcode);
        int n = data.length;
        if (n < 126) out.write(128 | n);
        else if (n <= 65535) { out.write(128 | 126); out.write(n >>> 8); out.write(n); }
        else throw new IOException("length");
        byte[] mask = new byte[4]; random.nextBytes(mask); out.write(mask);
        byte[] masked = data.clone(); for (int i=0;i<n;i++) masked[i] ^= mask[i & 3];
        out.write(masked); out.flush();
    }
    @Override public void close() {
        try { raw.close(); } catch (IOException ignored) { }
        Socket socket = tls; if (socket != null) try { socket.close(); } catch (IOException ignored) { }
    }
}
