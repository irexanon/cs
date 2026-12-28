package black.android.content.res;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRCompatibilityInfo {
  public static CompatibilityInfoStatic getWithException() {
    return CloneReflection.create(CompatibilityInfoStatic.class, null, true);
  }

  public static CompatibilityInfoStatic get() {
    return CloneReflection.create(CompatibilityInfoStatic.class, null, false);
  }

  public static CompatibilityInfoContext getWithException(final Object caller) {
    return CloneReflection.create(CompatibilityInfoContext.class, caller, true);
  }

  public static CompatibilityInfoContext get(final Object caller) {
    return CloneReflection.create(CompatibilityInfoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(CompatibilityInfoContext.class);
  }
}
