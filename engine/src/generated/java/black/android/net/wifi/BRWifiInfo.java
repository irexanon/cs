package black.android.net.wifi;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRWifiInfo {
  public static WifiInfoStatic getWithException() {
    return CloneReflection.create(WifiInfoStatic.class, null, true);
  }

  public static WifiInfoStatic get() {
    return CloneReflection.create(WifiInfoStatic.class, null, false);
  }

  public static WifiInfoContext getWithException(final Object caller) {
    return CloneReflection.create(WifiInfoContext.class, caller, true);
  }

  public static WifiInfoContext get(final Object caller) {
    return CloneReflection.create(WifiInfoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(WifiInfoContext.class);
  }
}
