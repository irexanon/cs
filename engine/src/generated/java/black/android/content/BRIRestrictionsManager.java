package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIRestrictionsManager {
  public static IRestrictionsManagerStatic getWithException() {
    return CloneReflection.create(IRestrictionsManagerStatic.class, null, true);
  }

  public static IRestrictionsManagerStatic get() {
    return CloneReflection.create(IRestrictionsManagerStatic.class, null, false);
  }

  public static IRestrictionsManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IRestrictionsManagerContext.class, caller, true);
  }

  public static IRestrictionsManagerContext get(final Object caller) {
    return CloneReflection.create(IRestrictionsManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IRestrictionsManagerContext.class);
  }
}
