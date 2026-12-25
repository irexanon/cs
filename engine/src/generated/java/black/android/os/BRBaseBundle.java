package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRBaseBundle {
  public static BaseBundleStatic getWithException() {
    return CloneReflection.create(BaseBundleStatic.class, null, true);
  }

  public static BaseBundleStatic get() {
    return CloneReflection.create(BaseBundleStatic.class, null, false);
  }

  public static BaseBundleContext getWithException(final Object caller) {
    return CloneReflection.create(BaseBundleContext.class, caller, true);
  }

  public static BaseBundleContext get(final Object caller) {
    return CloneReflection.create(BaseBundleContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(BaseBundleContext.class);
  }
}
