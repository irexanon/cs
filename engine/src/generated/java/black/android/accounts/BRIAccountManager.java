package black.android.accounts;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAccountManager {
  public static IAccountManagerStatic getWithException() {
    return CloneReflection.create(IAccountManagerStatic.class, null, true);
  }

  public static IAccountManagerStatic get() {
    return CloneReflection.create(IAccountManagerStatic.class, null, false);
  }

  public static IAccountManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IAccountManagerContext.class, caller, true);
  }

  public static IAccountManagerContext get(final Object caller) {
    return CloneReflection.create(IAccountManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAccountManagerContext.class);
  }
}
