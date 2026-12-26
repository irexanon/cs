package black.android.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRDisplay {
  public static DisplayStatic getWithException() {
    return CloneReflection.create(DisplayStatic.class, null, true);
  }

  public static DisplayStatic get() {
    return CloneReflection.create(DisplayStatic.class, null, false);
  }

  public static DisplayContext getWithException(final Object caller) {
    return CloneReflection.create(DisplayContext.class, caller, true);
  }

  public static DisplayContext get(final Object caller) {
    return CloneReflection.create(DisplayContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(DisplayContext.class);
  }
}
