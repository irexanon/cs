package black.android.net.wifi;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIWifiManager {
  public static IWifiManagerStatic getWithException() {
    return CloneReflection.create(IWifiManagerStatic.class, null, true);
  }

  public static IWifiManagerStatic get() {
    return CloneReflection.create(IWifiManagerStatic.class, null, false);
  }

  public static IWifiManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IWifiManagerContext.class, caller, true);
  }

  public static IWifiManagerContext get(final Object caller) {
    return CloneReflection.create(IWifiManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IWifiManagerContext.class);
  }
}
