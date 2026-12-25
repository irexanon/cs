package black.android.net.wifi;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRWifiScanner {
  public static WifiScannerStatic getWithException() {
    return CloneReflection.create(WifiScannerStatic.class, null, true);
  }

  public static WifiScannerStatic get() {
    return CloneReflection.create(WifiScannerStatic.class, null, false);
  }

  public static WifiScannerContext getWithException(final Object caller) {
    return CloneReflection.create(WifiScannerContext.class, caller, true);
  }

  public static WifiScannerContext get(final Object caller) {
    return CloneReflection.create(WifiScannerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(WifiScannerContext.class);
  }
}
