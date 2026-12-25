package black.android.view;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRCompatibilityInfoHolder {
  public static CompatibilityInfoHolderStatic getWithException() {
    return CloneReflection.create(CompatibilityInfoHolderStatic.class, null, true);
  }

  public static CompatibilityInfoHolderStatic get() {
    return CloneReflection.create(CompatibilityInfoHolderStatic.class, null, false);
  }

  public static CompatibilityInfoHolderContext getWithException(final Object caller) {
    return CloneReflection.create(CompatibilityInfoHolderContext.class, caller, true);
  }

  public static CompatibilityInfoHolderContext get(final Object caller) {
    return CloneReflection.create(CompatibilityInfoHolderContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(CompatibilityInfoHolderContext.class);
  }
}
