package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRGpsStatus {
  public static GpsStatusStatic getWithException() {
    return CloneReflection.create(GpsStatusStatic.class, null, true);
  }

  public static GpsStatusStatic get() {
    return CloneReflection.create(GpsStatusStatic.class, null, false);
  }

  public static GpsStatusContext getWithException(final Object caller) {
    return CloneReflection.create(GpsStatusContext.class, caller, true);
  }

  public static GpsStatusContext get(final Object caller) {
    return CloneReflection.create(GpsStatusContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(GpsStatusContext.class);
  }
}
