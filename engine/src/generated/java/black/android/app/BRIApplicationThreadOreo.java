package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIApplicationThreadOreo {
  public static IApplicationThreadOreoStatic getWithException() {
    return CloneReflection.create(IApplicationThreadOreoStatic.class, null, true);
  }

  public static IApplicationThreadOreoStatic get() {
    return CloneReflection.create(IApplicationThreadOreoStatic.class, null, false);
  }

  public static IApplicationThreadOreoContext getWithException(final Object caller) {
    return CloneReflection.create(IApplicationThreadOreoContext.class, caller, true);
  }

  public static IApplicationThreadOreoContext get(final Object caller) {
    return CloneReflection.create(IApplicationThreadOreoContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IApplicationThreadOreoContext.class);
  }
}
