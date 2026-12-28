package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRDropBoxManager {
  public static DropBoxManagerStatic getWithException() {
    return CloneReflection.create(DropBoxManagerStatic.class, null, true);
  }

  public static DropBoxManagerStatic get() {
    return CloneReflection.create(DropBoxManagerStatic.class, null, false);
  }

  public static DropBoxManagerContext getWithException(final Object caller) {
    return CloneReflection.create(DropBoxManagerContext.class, caller, true);
  }

  public static DropBoxManagerContext get(final Object caller) {
    return CloneReflection.create(DropBoxManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(DropBoxManagerContext.class);
  }
}
