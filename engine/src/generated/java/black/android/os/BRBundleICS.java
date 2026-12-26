package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRBundleICS {
  public static BundleICSStatic getWithException() {
    return CloneReflection.create(BundleICSStatic.class, null, true);
  }

  public static BundleICSStatic get() {
    return CloneReflection.create(BundleICSStatic.class, null, false);
  }

  public static BundleICSContext getWithException(final Object caller) {
    return CloneReflection.create(BundleICSContext.class, caller, true);
  }

  public static BundleICSContext get(final Object caller) {
    return CloneReflection.create(BundleICSContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(BundleICSContext.class);
  }
}
