package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRILocationManager {
  public static ILocationManagerStatic getWithException() {
    return CloneReflection.create(ILocationManagerStatic.class, null, true);
  }

  public static ILocationManagerStatic get() {
    return CloneReflection.create(ILocationManagerStatic.class, null, false);
  }

  public static ILocationManagerContext getWithException(final Object caller) {
    return CloneReflection.create(ILocationManagerContext.class, caller, true);
  }

  public static ILocationManagerContext get(final Object caller) {
    return CloneReflection.create(ILocationManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ILocationManagerContext.class);
  }
}
