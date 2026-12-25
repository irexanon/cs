package black.com.android.internal.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRUserManager {
  public static UserManagerStatic getWithException() {
    return CloneReflection.create(UserManagerStatic.class, null, true);
  }

  public static UserManagerStatic get() {
    return CloneReflection.create(UserManagerStatic.class, null, false);
  }

  public static UserManagerContext getWithException(final Object caller) {
    return CloneReflection.create(UserManagerContext.class, caller, true);
  }

  public static UserManagerContext get(final Object caller) {
    return CloneReflection.create(UserManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(UserManagerContext.class);
  }
}
