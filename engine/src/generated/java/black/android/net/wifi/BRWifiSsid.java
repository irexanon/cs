package black.android.net.wifi;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRWifiSsid {
  public static WifiSsidStatic getWithException() {
    return CloneReflection.create(WifiSsidStatic.class, null, true);
  }

  public static WifiSsidStatic get() {
    return CloneReflection.create(WifiSsidStatic.class, null, false);
  }

  public static WifiSsidContext getWithException(final Object caller) {
    return CloneReflection.create(WifiSsidContext.class, caller, true);
  }

  public static WifiSsidContext get(final Object caller) {
    return CloneReflection.create(WifiSsidContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(WifiSsidContext.class);
  }
}
