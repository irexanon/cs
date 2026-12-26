package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRStrictMode {
  public static StrictModeStatic getWithException() {
    return CloneReflection.create(StrictModeStatic.class, null, true);
  }

  public static StrictModeStatic get() {
    return CloneReflection.create(StrictModeStatic.class, null, false);
  }

  public static StrictModeContext getWithException(final Object caller) {
    return CloneReflection.create(StrictModeContext.class, caller, true);
  }

  public static StrictModeContext get(final Object caller) {
    return CloneReflection.create(StrictModeContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(StrictModeContext.class);
  }
}
