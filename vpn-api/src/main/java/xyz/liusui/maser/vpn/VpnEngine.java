package xyz.liusui.maser.vpn;

/** Stable host-owned ABI. One instance per connection. No Android component or framework DTO crosses this boundary. */
public interface VpnEngine {
    int API_VERSION = 1;
    /** Must invoke the actual native binding, without opening a tunnel. */
    String selfTest();
    /** UTF-8 JSON; host serializes lifecycle calls on a worker thread. */
    void start(VpnHost host, String configJson) throws Exception;
    /** Idempotent; must release all owned descriptors and join workers. */
    void stop();
}
