package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRApplicationThreadNative {
  public static ApplicationThreadNativeStatic getWithException() {
    return CloneReflection.create(ApplicationThreadNativeStatic.class, null, true);
  }

  public static ApplicationThreadNativeStatic get() {
    return CloneReflection.create(ApplicationThreadNativeStatic.class, null, false);
  }

  public static ApplicationThreadNativeContext getWithException(final Object caller) {
    return CloneReflection.create(ApplicationThreadNativeContext.class, caller, true);
  }

  public static ApplicationThreadNativeContext get(final Object caller) {
    return CloneReflection.create(ApplicationThreadNativeContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ApplicationThreadNativeContext.class);
  }
}
