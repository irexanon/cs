package black.android.net;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNetworkInfo {
  public static NetworkInfoStatic getWithException() {
    return CloneReflection.create(NetworkInfoStatic.class, null, true);
  }

  public static NetworkInfoStatic get() {
    return CloneReflection.create(NetworkInfoStatic.class, null, false);
  }

  public static NetworkInfoContext getWithException(final Object caller) {
    return CloneReflection.create(NetworkInfoContext.class, caller, true);
  }

  public static NetworkInfoContext get(final Object caller) {
    return CloneReflection.create(NetworkInfoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NetworkInfoContext.class);
  }
}
