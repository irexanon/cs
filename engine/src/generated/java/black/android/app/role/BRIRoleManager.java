package black.android.app.role;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIRoleManager {
  public static IRoleManagerStatic getWithException() {
    return CloneReflection.create(IRoleManagerStatic.class, null, true);
  }

  public static IRoleManagerStatic get() {
    return CloneReflection.create(IRoleManagerStatic.class, null, false);
  }

  public static IRoleManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IRoleManagerContext.class, caller, true);
  }

  public static IRoleManagerContext get(final Object caller) {
    return CloneReflection.create(IRoleManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IRoleManagerContext.class);
  }
}
