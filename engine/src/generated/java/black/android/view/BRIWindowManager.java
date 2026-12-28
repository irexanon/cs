package black.android.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIWindowManager {
  public static IWindowManagerStatic getWithException() {
    return CloneReflection.create(IWindowManagerStatic.class, null, true);
  }

  public static IWindowManagerStatic get() {
    return CloneReflection.create(IWindowManagerStatic.class, null, false);
  }

  public static IWindowManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IWindowManagerContext.class, caller, true);
  }

  public static IWindowManagerContext get(final Object caller) {
    return CloneReflection.create(IWindowManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IWindowManagerContext.class);
  }
}
