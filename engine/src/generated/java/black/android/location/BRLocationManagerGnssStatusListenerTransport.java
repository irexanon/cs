package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLocationManagerGnssStatusListenerTransport {
  public static LocationManagerGnssStatusListenerTransportStatic getWithException() {
    return CloneReflection.create(LocationManagerGnssStatusListenerTransportStatic.class, null, true);
  }

  public static LocationManagerGnssStatusListenerTransportStatic get() {
    return CloneReflection.create(LocationManagerGnssStatusListenerTransportStatic.class, null, false);
  }

  public static LocationManagerGnssStatusListenerTransportContext getWithException(
      final Object caller) {
    return CloneReflection.create(LocationManagerGnssStatusListenerTransportContext.class, caller, true);
  }

  public static LocationManagerGnssStatusListenerTransportContext get(final Object caller) {
    return CloneReflection.create(LocationManagerGnssStatusListenerTransportContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LocationManagerGnssStatusListenerTransportContext.class);
  }
}
