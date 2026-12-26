package black.android.hardware.display;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRDisplayManagerGlobal {
  public static DisplayManagerGlobalStatic getWithException() {
    return CloneReflection.create(DisplayManagerGlobalStatic.class, null, true);
  }

  public static DisplayManagerGlobalStatic get() {
    return CloneReflection.create(DisplayManagerGlobalStatic.class, null, false);
  }

  public static DisplayManagerGlobalContext getWithException(final Object caller) {
    return CloneReflection.create(DisplayManagerGlobalContext.class, caller, true);
  }

  public static DisplayManagerGlobalContext get(final Object caller) {
    return CloneReflection.create(DisplayManagerGlobalContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(DisplayManagerGlobalContext.class);
  }
}
