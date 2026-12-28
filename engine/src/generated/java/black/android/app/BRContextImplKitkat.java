package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRContextImplKitkat {
  public static ContextImplKitkatStatic getWithException() {
    return CloneReflection.create(ContextImplKitkatStatic.class, null, true);
  }

  public static ContextImplKitkatStatic get() {
    return CloneReflection.create(ContextImplKitkatStatic.class, null, false);
  }

  public static ContextImplKitkatContext getWithException(final Object caller) {
    return CloneReflection.create(ContextImplKitkatContext.class, caller, true);
  }

  public static ContextImplKitkatContext get(final Object caller) {
    return CloneReflection.create(ContextImplKitkatContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ContextImplKitkatContext.class);
  }
}
