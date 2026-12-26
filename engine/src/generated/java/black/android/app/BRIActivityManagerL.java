package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIActivityManagerL {
  public static IActivityManagerLStatic getWithException() {
    return CloneReflection.create(IActivityManagerLStatic.class, null, true);
  }

  public static IActivityManagerLStatic get() {
    return CloneReflection.create(IActivityManagerLStatic.class, null, false);
  }

  public static IActivityManagerLContext getWithException(final Object caller) {
    return CloneReflection.create(IActivityManagerLContext.class, caller, true);
  }

  public static IActivityManagerLContext get(final Object caller) {
    return CloneReflection.create(IActivityManagerLContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IActivityManagerLContext.class);
  }
}
