package black.android.net;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIConnectivityManager {
  public static IConnectivityManagerStatic getWithException() {
    return CloneReflection.create(IConnectivityManagerStatic.class, null, true);
  }

  public static IConnectivityManagerStatic get() {
    return CloneReflection.create(IConnectivityManagerStatic.class, null, false);
  }

  public static IConnectivityManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IConnectivityManagerContext.class, caller, true);
  }

  public static IConnectivityManagerContext get(final Object caller) {
    return CloneReflection.create(IConnectivityManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IConnectivityManagerContext.class);
  }
}
