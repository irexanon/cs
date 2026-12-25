package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIActivityManagerN {
  public static IActivityManagerNStatic getWithException() {
    return CloneReflection.create(IActivityManagerNStatic.class, null, true);
  }

  public static IActivityManagerNStatic get() {
    return CloneReflection.create(IActivityManagerNStatic.class, null, false);
  }

  public static IActivityManagerNContext getWithException(final Object caller) {
    return CloneReflection.create(IActivityManagerNContext.class, caller, true);
  }

  public static IActivityManagerNContext get(final Object caller) {
    return CloneReflection.create(IActivityManagerNContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IActivityManagerNContext.class);
  }
}
