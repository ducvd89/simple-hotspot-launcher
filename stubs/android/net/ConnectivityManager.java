package android.net;

/** Compile-time only: hotspot calls that exist on the device but not in the public SDK. */
public class ConnectivityManager {
    public static final int TYPE_MOBILE = 0;
    public abstract static class OnStartTetheringCallback {
        public void onTetheringStarted() { }
        public void onTetheringFailed() { }
    }
    public void startTethering(int type, boolean showProvisioningUi, OnStartTetheringCallback cb) { throw new RuntimeException(); }
    public void stopTethering(int type) { throw new RuntimeException(); }
}
