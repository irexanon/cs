package black.android.net.wifi;


import com.silospace.reflection.annotation.BClassName;
import com.silospace.reflection.annotation.BStaticField;

@BClassName("android.net.wifi.WifiScanner")
public interface WifiScanner {
    @BStaticField
    String GET_AVAILABLE_CHANNELS_EXTRA();
}
