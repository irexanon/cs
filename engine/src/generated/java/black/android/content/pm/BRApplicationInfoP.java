package black.android.content.pm;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRApplicationInfoP {
  public static ApplicationInfoPStatic getWithException() {
    return CloneReflection.create(ApplicationInfoPStatic.class, null, true);
  }

  public static ApplicationInfoPStatic get() {
    return CloneReflection.create(ApplicationInfoPStatic.class, null, false);
  }

  public static ApplicationInfoPContext getWithException(final Object caller) {
    return CloneReflection.create(ApplicationInfoPContext.class, caller, true);
  }

  public static ApplicationInfoPContext get(final Object caller) {
    return CloneReflection.create(ApplicationInfoPContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ApplicationInfoPContext.class);
  }
}
