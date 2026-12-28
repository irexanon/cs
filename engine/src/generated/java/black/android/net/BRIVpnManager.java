package black.android.net;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIVpnManager {
  public static IVpnManagerStatic getWithException() {
    return CloneReflection.create(IVpnManagerStatic.class, null, true);
  }

  public static IVpnManagerStatic get() {
    return CloneReflection.create(IVpnManagerStatic.class, null, false);
  }

  public static IVpnManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IVpnManagerContext.class, caller, true);
  }

  public static IVpnManagerContext get(final Object caller) {
    return CloneReflection.create(IVpnManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IVpnManagerContext.class);
  }
}
