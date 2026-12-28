package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLocationManagerListenerTransport {
  public static LocationManagerListenerTransportStatic getWithException() {
    return CloneReflection.create(LocationManagerListenerTransportStatic.class, null, true);
  }

  public static LocationManagerListenerTransportStatic get() {
    return CloneReflection.create(LocationManagerListenerTransportStatic.class, null, false);
  }

  public static LocationManagerListenerTransportContext getWithException(final Object caller) {
    return CloneReflection.create(LocationManagerListenerTransportContext.class, caller, true);
  }

  public static LocationManagerListenerTransportContext get(final Object caller) {
    return CloneReflection.create(LocationManagerListenerTransportContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LocationManagerListenerTransportContext.class);
  }
}
