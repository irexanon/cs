package black.android.hardware.display;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIDisplayManager {
  public static IDisplayManagerStatic getWithException() {
    return CloneReflection.create(IDisplayManagerStatic.class, null, true);
  }

  public static IDisplayManagerStatic get() {
    return CloneReflection.create(IDisplayManagerStatic.class, null, false);
  }

  public static IDisplayManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IDisplayManagerContext.class, caller, true);
  }

  public static IDisplayManagerContext get(final Object caller) {
    return CloneReflection.create(IDisplayManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IDisplayManagerContext.class);
  }
}
