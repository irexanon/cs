package black.libcore.io;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BROs {
  public static OsStatic getWithException() {
    return CloneReflection.create(OsStatic.class, null, true);
  }

  public static OsStatic get() {
    return CloneReflection.create(OsStatic.class, null, false);
  }

  public static OsContext getWithException(final Object caller) {
    return CloneReflection.create(OsContext.class, caller, true);
  }

  public static OsContext get(final Object caller) {
    return CloneReflection.create(OsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(OsContext.class);
  }
}
