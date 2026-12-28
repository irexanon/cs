package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityManagerNative {
  public static ActivityManagerNativeStatic getWithException() {
    return CloneReflection.create(ActivityManagerNativeStatic.class, null, true);
  }

  public static ActivityManagerNativeStatic get() {
    return CloneReflection.create(ActivityManagerNativeStatic.class, null, false);
  }

  public static ActivityManagerNativeContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityManagerNativeContext.class, caller, true);
  }

  public static ActivityManagerNativeContext get(final Object caller) {
    return CloneReflection.create(ActivityManagerNativeContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityManagerNativeContext.class);
  }
}
