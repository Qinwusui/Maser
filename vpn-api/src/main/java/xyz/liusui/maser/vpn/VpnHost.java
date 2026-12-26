package xyz.liusui.maser.vpn;

public interface VpnHost {
    boolean protect(int fd);
    /** Creates an IPv4 tunnel. Routes are CIDR strings. On success the engine owns the returned fd. */
    int establish(String address, int prefix, int mtu, String[] routes);
    void connected(String address);
    void reconnecting();
    /** Report a fixed diagnostic code only; never include credentials. */
    void failed(String code);
}
