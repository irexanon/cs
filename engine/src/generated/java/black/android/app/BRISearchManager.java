package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRISearchManager {
  public static ISearchManagerStatic getWithException() {
    return CloneReflection.create(ISearchManagerStatic.class, null, true);
  }

  public static ISearchManagerStatic get() {
    return CloneReflection.create(ISearchManagerStatic.class, null, false);
  }

  public static ISearchManagerContext getWithException(final Object caller) {
    return CloneReflection.create(ISearchManagerContext.class, caller, true);
  }

  public static ISearchManagerContext get(final Object caller) {
    return CloneReflection.create(ISearchManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ISearchManagerContext.class);
  }
}
