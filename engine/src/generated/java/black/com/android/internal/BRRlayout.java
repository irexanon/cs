package black.com.android.internal;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRRlayout {
  public static RlayoutStatic getWithException() {
    return CloneReflection.create(RlayoutStatic.class, null, true);
  }

  public static RlayoutStatic get() {
    return CloneReflection.create(RlayoutStatic.class, null, false);
  }

  public static RlayoutContext getWithException(final Object caller) {
    return CloneReflection.create(RlayoutContext.class, caller, true);
  }

  public static RlayoutContext get(final Object caller) {
    return CloneReflection.create(RlayoutContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(RlayoutContext.class);
  }
}
