package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIActivityManager {
  public static IActivityManagerStatic getWithException() {
    return CloneReflection.create(IActivityManagerStatic.class, null, true);
  }

  public static IActivityManagerStatic get() {
    return CloneReflection.create(IActivityManagerStatic.class, null, false);
  }

  public static IActivityManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IActivityManagerContext.class, caller, true);
  }

  public static IActivityManagerContext get(final Object caller) {
    return CloneReflection.create(IActivityManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IActivityManagerContext.class);
  }
}
