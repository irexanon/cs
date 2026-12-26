package black.android.os.storage;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIStorageManager {
  public static IStorageManagerStatic getWithException() {
    return CloneReflection.create(IStorageManagerStatic.class, null, true);
  }

  public static IStorageManagerStatic get() {
    return CloneReflection.create(IStorageManagerStatic.class, null, false);
  }

  public static IStorageManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IStorageManagerContext.class, caller, true);
  }

  public static IStorageManagerContext get(final Object caller) {
    return CloneReflection.create(IStorageManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IStorageManagerContext.class);
  }
}
