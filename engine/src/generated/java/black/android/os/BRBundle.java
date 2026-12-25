package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRBundle {
  public static BundleStatic getWithException() {
    return CloneReflection.create(BundleStatic.class, null, true);
  }

  public static BundleStatic get() {
    return CloneReflection.create(BundleStatic.class, null, false);
  }

  public static BundleContext getWithException(final Object caller) {
    return CloneReflection.create(BundleContext.class, caller, true);
  }

  public static BundleContext get(final Object caller) {
    return CloneReflection.create(BundleContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(BundleContext.class);
  }
}
