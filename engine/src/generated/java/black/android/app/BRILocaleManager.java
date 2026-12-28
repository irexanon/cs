package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRILocaleManager {
  public static ILocaleManagerStatic getWithException() {
    return CloneReflection.create(ILocaleManagerStatic.class, null, true);
  }

  public static ILocaleManagerStatic get() {
    return CloneReflection.create(ILocaleManagerStatic.class, null, false);
  }

  public static ILocaleManagerContext getWithException(final Object caller) {
    return CloneReflection.create(ILocaleManagerContext.class, caller, true);
  }

  public static ILocaleManagerContext get(final Object caller) {
    return CloneReflection.create(ILocaleManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ILocaleManagerContext.class);
  }
}
