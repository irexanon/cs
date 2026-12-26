package black.android.os.storage;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRStorageManager {
  public static StorageManagerStatic getWithException() {
    return CloneReflection.create(StorageManagerStatic.class, null, true);
  }

  public static StorageManagerStatic get() {
    return CloneReflection.create(StorageManagerStatic.class, null, false);
  }

  public static StorageManagerContext getWithException(final Object caller) {
    return CloneReflection.create(StorageManagerContext.class, caller, true);
  }

  public static StorageManagerContext get(final Object caller) {
    return CloneReflection.create(StorageManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(StorageManagerContext.class);
  }
}
