package black.android.permission;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIPermissionManager {
  public static IPermissionManagerStatic getWithException() {
    return CloneReflection.create(IPermissionManagerStatic.class, null, true);
  }

  public static IPermissionManagerStatic get() {
    return CloneReflection.create(IPermissionManagerStatic.class, null, false);
  }

  public static IPermissionManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IPermissionManagerContext.class, caller, true);
  }

  public static IPermissionManagerContext get(final Object caller) {
    return CloneReflection.create(IPermissionManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IPermissionManagerContext.class);
  }
}
