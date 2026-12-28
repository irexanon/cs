package black.android.view.accessibility;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAccessibilityManager {
  public static IAccessibilityManagerStatic getWithException() {
    return CloneReflection.create(IAccessibilityManagerStatic.class, null, true);
  }

  public static IAccessibilityManagerStatic get() {
    return CloneReflection.create(IAccessibilityManagerStatic.class, null, false);
  }

  public static IAccessibilityManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IAccessibilityManagerContext.class, caller, true);
  }

  public static IAccessibilityManagerContext get(final Object caller) {
    return CloneReflection.create(IAccessibilityManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAccessibilityManagerContext.class);
  }
}
