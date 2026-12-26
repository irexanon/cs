package black.libcore.io;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLibcore {
  public static LibcoreStatic getWithException() {
    return CloneReflection.create(LibcoreStatic.class, null, true);
  }

  public static LibcoreStatic get() {
    return CloneReflection.create(LibcoreStatic.class, null, false);
  }

  public static LibcoreContext getWithException(final Object caller) {
    return CloneReflection.create(LibcoreContext.class, caller, true);
  }

  public static LibcoreContext get(final Object caller) {
    return CloneReflection.create(LibcoreContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LibcoreContext.class);
  }
}
