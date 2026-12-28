package black.android.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAutoFillManager {
  public static IAutoFillManagerStatic getWithException() {
    return CloneReflection.create(IAutoFillManagerStatic.class, null, true);
  }

  public static IAutoFillManagerStatic get() {
    return CloneReflection.create(IAutoFillManagerStatic.class, null, false);
  }

  public static IAutoFillManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IAutoFillManagerContext.class, caller, true);
  }

  public static IAutoFillManagerContext get(final Object caller) {
    return CloneReflection.create(IAutoFillManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAutoFillManagerContext.class);
  }
}
