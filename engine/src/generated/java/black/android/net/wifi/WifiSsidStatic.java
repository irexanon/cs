package black.android.net.wifi;

import com.silospace.reflection.annotation.BClassNameNotProcess;
import com.silospace.reflection.annotation.BMethodCheckNotProcess;
import java.lang.Object;
import java.lang.String;
import java.lang.reflect.Method;

@BClassNameNotProcess("android.net.wifi.WifiSsid")
public interface WifiSsidStatic {
  @BMethodCheckNotProcess
  Method _check_createFromAsciiEncoded(String asciiEncoded);

  Object createFromAsciiEncoded(String asciiEncoded);
}
