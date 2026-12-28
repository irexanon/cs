package black.android.view.accessibility;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAccessibilityManagerStub {
  public static IAccessibilityManagerStubStatic getWithException() {
    return CloneReflection.create(IAccessibilityManagerStubStatic.class, null, true);
  }

  public static IAccessibilityManagerStubStatic get() {
    return CloneReflection.create(IAccessibilityManagerStubStatic.class, null, false);
  }

  public static IAccessibilityManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IAccessibilityManagerStubContext.class, caller, true);
  }

  public static IAccessibilityManagerStubContext get(final Object caller) {
    return CloneReflection.create(IAccessibilityManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAccessibilityManagerStubContext.class);
  }
}
