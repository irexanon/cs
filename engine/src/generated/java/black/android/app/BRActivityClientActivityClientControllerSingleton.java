package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityClientActivityClientControllerSingleton {
  public static ActivityClientActivityClientControllerSingletonStatic getWithException() {
    return CloneReflection.create(ActivityClientActivityClientControllerSingletonStatic.class, null, true);
  }

  public static ActivityClientActivityClientControllerSingletonStatic get() {
    return CloneReflection.create(ActivityClientActivityClientControllerSingletonStatic.class, null, false);
  }

  public static ActivityClientActivityClientControllerSingletonContext getWithException(
      final Object caller) {
    return CloneReflection.create(ActivityClientActivityClientControllerSingletonContext.class, caller, true);
  }

  public static ActivityClientActivityClientControllerSingletonContext get(final Object caller) {
    return CloneReflection.create(ActivityClientActivityClientControllerSingletonContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityClientActivityClientControllerSingletonContext.class);
  }
}
