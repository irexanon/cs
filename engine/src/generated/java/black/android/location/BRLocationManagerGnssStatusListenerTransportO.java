package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLocationManagerGnssStatusListenerTransportO {
  public static LocationManagerGnssStatusListenerTransportOStatic getWithException() {
    return CloneReflection.create(LocationManagerGnssStatusListenerTransportOStatic.class, null, true);
  }

  public static LocationManagerGnssStatusListenerTransportOStatic get() {
    return CloneReflection.create(LocationManagerGnssStatusListenerTransportOStatic.class, null, false);
  }

  public static LocationManagerGnssStatusListenerTransportOContext getWithException(
      final Object caller) {
    return CloneReflection.create(LocationManagerGnssStatusListenerTransportOContext.class, caller, true);
  }

  public static LocationManagerGnssStatusListenerTransportOContext get(final Object caller) {
    return CloneReflection.create(LocationManagerGnssStatusListenerTransportOContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LocationManagerGnssStatusListenerTransportOContext.class);
  }
}
