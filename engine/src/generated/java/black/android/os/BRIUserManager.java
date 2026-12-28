package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIUserManager {
  public static IUserManagerStatic getWithException() {
    return CloneReflection.create(IUserManagerStatic.class, null, true);
  }

  public static IUserManagerStatic get() {
    return CloneReflection.create(IUserManagerStatic.class, null, false);
  }

  public static IUserManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IUserManagerContext.class, caller, true);
  }

  public static IUserManagerContext get(final Object caller) {
    return CloneReflection.create(IUserManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IUserManagerContext.class);
  }
}
