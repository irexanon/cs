package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLocationManagerGpsStatusListenerTransport {
  public static LocationManagerGpsStatusListenerTransportStatic getWithException() {
    return CloneReflection.create(LocationManagerGpsStatusListenerTransportStatic.class, null, true);
  }

  public static LocationManagerGpsStatusListenerTransportStatic get() {
    return CloneReflection.create(LocationManagerGpsStatusListenerTransportStatic.class, null, false);
  }

  public static LocationManagerGpsStatusListenerTransportContext getWithException(
      final Object caller) {
    return CloneReflection.create(LocationManagerGpsStatusListenerTransportContext.class, caller, true);
  }

  public static LocationManagerGpsStatusListenerTransportContext get(final Object caller) {
    return CloneReflection.create(LocationManagerGpsStatusListenerTransportContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LocationManagerGpsStatusListenerTransportContext.class);
  }
}
