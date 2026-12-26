package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLocationManagerGpsStatusListenerTransportVIVO {
  public static LocationManagerGpsStatusListenerTransportVIVOStatic getWithException() {
    return CloneReflection.create(LocationManagerGpsStatusListenerTransportVIVOStatic.class, null, true);
  }

  public static LocationManagerGpsStatusListenerTransportVIVOStatic get() {
    return CloneReflection.create(LocationManagerGpsStatusListenerTransportVIVOStatic.class, null, false);
  }

  public static LocationManagerGpsStatusListenerTransportVIVOContext getWithException(
      final Object caller) {
    return CloneReflection.create(LocationManagerGpsStatusListenerTransportVIVOContext.class, caller, true);
  }

  public static LocationManagerGpsStatusListenerTransportVIVOContext get(final Object caller) {
    return CloneReflection.create(LocationManagerGpsStatusListenerTransportVIVOContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LocationManagerGpsStatusListenerTransportVIVOContext.class);
  }
}
