package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLocationManager {
  public static LocationManagerStatic getWithException() {
    return CloneReflection.create(LocationManagerStatic.class, null, true);
  }

  public static LocationManagerStatic get() {
    return CloneReflection.create(LocationManagerStatic.class, null, false);
  }

  public static LocationManagerContext getWithException(final Object caller) {
    return CloneReflection.create(LocationManagerContext.class, caller, true);
  }

  public static LocationManagerContext get(final Object caller) {
    return CloneReflection.create(LocationManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LocationManagerContext.class);
  }
}
