package black.android.graphics;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRCompatibility {
  public static CompatibilityStatic getWithException() {
    return CloneReflection.create(CompatibilityStatic.class, null, true);
  }

  public static CompatibilityStatic get() {
    return CloneReflection.create(CompatibilityStatic.class, null, false);
  }

  public static CompatibilityContext getWithException(final Object caller) {
    return CloneReflection.create(CompatibilityContext.class, caller, true);
  }

  public static CompatibilityContext get(final Object caller) {
    return CloneReflection.create(CompatibilityContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(CompatibilityContext.class);
  }
}
