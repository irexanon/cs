package black.com.android.internal.net;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRVpnConfig {
  public static VpnConfigStatic getWithException() {
    return CloneReflection.create(VpnConfigStatic.class, null, true);
  }

  public static VpnConfigStatic get() {
    return CloneReflection.create(VpnConfigStatic.class, null, false);
  }

  public static VpnConfigContext getWithException(final Object caller) {
    return CloneReflection.create(VpnConfigContext.class, caller, true);
  }

  public static VpnConfigContext get(final Object caller) {
    return CloneReflection.create(VpnConfigContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(VpnConfigContext.class);
  }
}
